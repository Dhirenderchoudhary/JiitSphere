const mongoose = require('mongoose');
const NodeCache = require('node-cache');
const Material = require('../models/Material');
const asyncHandler = require('../middlewares/asyncHandler');
const { buildPublicUrl } = require('../services/s3Service');

const materialsCache = new NodeCache({ stdTTL: 30, maxKeys: 500 });

const normalizeOption = (value) => String(value || '').trim();

const FILTER_OPTIONS_CACHE_TTL_MS = 30 * 1000;
const BROWSE_OPTIONS_CACHE_TTL_MS = 20 * 1000;
const MAX_BROWSE_CACHE_ENTRIES = 150;

let filterOptionsCache = null;
const filterOptionsKey = Symbol('filterOptions');
const pendingReads = new Map();

const browseOptionsCache = new Map();
const browseInFlight = new Map();

const invalidateMaterialCaches = () => {
  materialsCache.flushAll();
  filterOptionsCache = null;
  pendingReads.clear();
};

const shareRead = (key, load, cache) => {
  const pending = pendingReads.get(key);
  if (pending) {
    pending.shared = true;
    return pending.promise;
  }

  const entry = { shared: false };
  const isCurrent = () => pendingReads.get(key) === entry;
  entry.promise = load()
    .catch((error) => {
      if (!entry.shared || !isCurrent()) throw error;
      return load();
    })
    .then((data) => {
      if (isCurrent()) cache(data);
      return data;
    })
    .finally(() => {
      if (isCurrent()) pendingReads.delete(key);
    });
  pendingReads.set(key, entry);
  return entry.promise;
};

const createHttpError = (statusCode, message) => {
  const error = new Error(message);
  error.statusCode = statusCode;
  return error;
};

const parseOptionalInt = (value, label, { min, max }) => {
  if (value === undefined || value === null || value === '') return null;
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed < min || parsed > max) {
    throw createHttpError(400, `${label} must be an integer between ${min} and ${max}`);
  }
  return parsed;
};

const parsePositiveInt = (
  value,
  label,
  fallback,
  { min = 1, max = Number.MAX_SAFE_INTEGER } = {}
) => {
  if (value === undefined || value === null || value === '') return fallback;
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed < min || parsed > max) {
    throw createHttpError(400, `${label} must be an integer between ${min} and ${max}`);
  }
  return parsed;
};

const now = () => Date.now();

// Links are built from the key on every read, so moving storage (AWS to R2,
// a new CDN domain) is a config change, never a database rewrite.
const withFileUrl = (material) =>
  material.s3Key ? { ...material, fileUrl: buildPublicUrl(material.s3Key) } : material;

const setBrowseCache = (key, value) => {
  browseOptionsCache.set(key, { expiresAt: now() + BROWSE_OPTIONS_CACHE_TTL_MS, data: value });
  if (browseOptionsCache.size <= MAX_BROWSE_CACHE_ENTRIES) return;

  const oldest = [...browseOptionsCache.entries()].sort(
    (a, b) => a[1].expiresAt - b[1].expiresAt
  )[0]?.[0];
  if (oldest) browseOptionsCache.delete(oldest);
};

const uniqueNaturalSort = (values = []) => {
  const normalized = values.map(normalizeOption).filter(Boolean);
  const unique = [...new Set(normalized.map((item) => item.toLowerCase()))];
  const originalMap = new Map();

  normalized.forEach((item) => {
    const key = item.toLowerCase();
    if (!originalMap.has(key)) {
      originalMap.set(key, item);
    }
  });

  return unique
    .map((key) => originalMap.get(key))
    .sort((a, b) => a.localeCompare(b, 'en', { numeric: true, sensitivity: 'base' }));
};

const loadMaterials = async (query, pageNumber, limitNumber) => {
  const skip = (pageNumber - 1) * limitNumber;
  const [items, total] = await Promise.all([
    Material.find(query)
      .sort({ year: 1, semester: 1, subject: 1, resourceType: 1, title: 1 })
      .skip(skip)
      .limit(limitNumber)
      .lean(),
    Material.countDocuments(query),
  ]);

  return {
    success: true,
    data: items.map(withFileUrl),
    pagination: {
      page: pageNumber,
      limit: limitNumber,
      total,
      totalPages: Math.ceil(total / limitNumber),
    },
  };
};

const getMaterials = asyncHandler(async (req, res) => {
  const {
    degree,
    branch,
    year,
    semester,
    subject,
    resourceType,
    search,
    page = 1,
    limit = 20,
  } = req.query;

  const query = { isPublished: true };

  if (degree) query.degree = String(degree);
  if (branch) query.branch = String(branch);
  const parsedYear = parseOptionalInt(year, 'year', { min: 1, max: 5 });
  const parsedSemester = parseOptionalInt(semester, 'semester', { min: 1, max: 10 });
  if (parsedYear !== null) query.year = parsedYear;
  if (parsedSemester !== null) query.semester = parsedSemester;
  if (subject) query.subject = String(subject);
  if (resourceType) query.resourceType = String(resourceType);

  if (search) {
    const trimmedSearch = String(search).trim().slice(0, 120);
    if (trimmedSearch) {
      query.$text = { $search: trimmedSearch };
    }
  }

  const cacheKey = JSON.stringify(req.query);
  const cachedData = materialsCache.get(cacheKey);
  if (cachedData) {
    return res.json({ ...cachedData, cached: true });
  }

  const pageNumber = parsePositiveInt(page, 'page', 1, { min: 1, max: 100000 });
  const limitNumber = parsePositiveInt(limit, 'limit', 20, { min: 1, max: 100 });
  const responseData = await shareRead(
    cacheKey,
    () => loadMaterials(query, pageNumber, limitNumber),
    (data) => materialsCache.set(cacheKey, data)
  );

  return res.json(responseData);
});

const getMaterialById = asyncHandler(async (req, res) => {
  if (!mongoose.Types.ObjectId.isValid(req.params.id)) {
    return res.status(404).json({ success: false, message: 'Material not found' });
  }

  const material = await Material.findById(req.params.id).lean();

  if (!material || !material.isPublished) {
    return res.status(404).json({ success: false, message: 'Material not found' });
  }

  return res.json({ success: true, data: withFileUrl(material) });
});

const loadFilterOptions = async () => {
  const [degrees, branches, years, semesters, subjects, resourceTypes] = await Promise.all([
    Material.distinct('degree', { isPublished: true }),
    Material.distinct('branch', { isPublished: true }),
    Material.distinct('year', { isPublished: true }),
    Material.distinct('semester', { isPublished: true }),
    Material.distinct('subject', { isPublished: true }),
    Material.distinct('resourceType', { isPublished: true }),
  ]);

  return {
    branches: uniqueNaturalSort(branches),
    years: years.sort((a, b) => a - b),
    semesters: semesters.sort((a, b) => a - b),
    subjects: uniqueNaturalSort(subjects),
    resourceTypes: uniqueNaturalSort(resourceTypes),
    degrees: uniqueNaturalSort(degrees),
  };
};

const getFilterOptions = asyncHandler(async (_req, res) => {
  if (filterOptionsCache?.expiresAt > now()) {
    return res.json({ success: true, data: filterOptionsCache.data, cached: true });
  }

  const data = await shareRead(filterOptionsKey, loadFilterOptions, (value) => {
    filterOptionsCache = { data: value, expiresAt: now() + FILTER_OPTIONS_CACHE_TTL_MS };
  });

  return res.json({ success: true, data });
});

const getBrowseOptions = asyncHandler(async (req, res) => {
  const query = { isPublished: true };
  if (req.query.degree) query.degree = String(req.query.degree);
  if (req.query.branch) query.branch = String(req.query.branch);
  const parsedYear = parseOptionalInt(req.query.year, 'year', { min: 1, max: 5 });
  const parsedSemester = parseOptionalInt(req.query.semester, 'semester', { min: 1, max: 10 });
  if (parsedYear !== null) query.year = parsedYear;
  if (parsedSemester !== null) query.semester = parsedSemester;
  if (req.query.subject) query.subject = String(req.query.subject);

  const cacheKey = JSON.stringify({
    degree: query.degree || '',
    branch: query.branch || '',
    year: query.year || '',
    semester: query.semester || '',
    subject: query.subject || '',
  });

  const cached = browseOptionsCache.get(cacheKey);
  if (cached && cached.expiresAt > now()) {
    return res.json({ success: true, data: cached.data, cached: true });
  }

  const inFlight = browseInFlight.get(cacheKey);
  if (inFlight) {
    const data = await inFlight;
    return res.json({ success: true, data, cached: true });
  }

  const computePromise = (async () => {
    const countsPromise = Material.aggregate([
      { $match: query },
      { $group: { _id: '$resourceType', count: { $sum: 1 } } },
    ]).exec();

    // Mongoose trims branch and subject for distinct but leaves $match unchanged.
    const hasPadding =
      query.branch !== query.branch?.trim() || query.subject !== query.subject?.trim();
    const optionsFor = async (field) => {
      if (hasPadding || query[field] === undefined) return Material.distinct(field, query);
      return (await countsPromise).length ? [query[field]] : [];
    };

    const [branches, years, semesters, subjects, resourceTypeGroups] = await Promise.all([
      optionsFor('branch'),
      optionsFor('year'),
      optionsFor('semester'),
      optionsFor('subject'),
      countsPromise,
    ]);

    const resourceTypeCounts = {};
    resourceTypeGroups.forEach((group) => {
      const type = normalizeOption(group?._id);
      if (type) resourceTypeCounts[type] = group.count;
    });

    const data = {
      branches: uniqueNaturalSort(branches),
      years: years.sort((a, b) => a - b),
      semesters: semesters.sort((a, b) => a - b),
      subjects: uniqueNaturalSort(subjects),
      resourceTypes: uniqueNaturalSort(Object.keys(resourceTypeCounts)),
      resourceTypeCounts,
    };

    setBrowseCache(cacheKey, data);
    return data;
  })();

  browseInFlight.set(cacheKey, computePromise);
  try {
    const data = await computePromise;
    return res.json({ success: true, data });
  } finally {
    browseInFlight.delete(cacheKey);
  }
});

module.exports = {
  invalidateMaterialCaches,
  getMaterials,
  getMaterialById,
  getFilterOptions,
  getBrowseOptions,
};
