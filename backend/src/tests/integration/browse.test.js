const request = require('supertest');
const app = require('../../app');
const Material = require('../../models/Material');

const course = { degree: 'BTech', year: 1, semester: 2, branch: 'CSE', subject: 'Math 2' };
const choices = { years: [1], semesters: [2], branches: ['CSE'], subjects: ['Math 2'] };
const browse = (query) =>
  request(app).get('/api/v1/materials/filters/browse').query(query).expect(200);

describe('Browse choices', () => {
  beforeEach(async () => {
    const material = {
      ...course,
      title: 'Notes',
      resourceType: 'Slides',
      fileType: 'pdf',
      fileSizeBytes: 123,
      fileUrl: 'https://files.invalid/notes.pdf',
    };
    await Material.create([
      { ...material, s3Key: '2.pdf' },
      { ...material, subject: 'Math 10', s3Key: '10.pdf' },
      { ...material, subject: 'Hidden', s3Key: 'hidden.pdf', isPublished: false },
    ]);
  });

  afterEach(() => jest.restoreAllMocks());

  it('reads distinct values only for unselected fields', async () => {
    const distinct = jest.spyOn(Material.collection, 'distinct');
    const full = await browse({ ...course, year: '01', semester: '2e0' });
    expect(full.body.data).toEqual({
      ...choices,
      resourceTypes: ['Slides'],
      resourceTypeCounts: { Slides: 1 },
    });
    expect(distinct).not.toHaveBeenCalled();

    const partial = await browse({ ...course, subject: '' });
    expect(partial.body.data.subjects).toEqual(['Math 2', 'Math 10']);
    expect(partial.body.data.resourceTypeCounts).toEqual({ Slides: 2 });
    expect(distinct).toHaveBeenCalledTimes(1);
  });

  it.each(['Hidden', 'math 2'])(
    'returns no choices for an unmatched subject %s',
    async (subject) => {
      const { body } = await browse({ ...course, subject });
      expect(body.data).toEqual({
        years: [],
        semesters: [],
        branches: [],
        subjects: [],
        resourceTypes: [],
        resourceTypeCounts: {},
      });
    }
  );

  it.each(['branch', 'subject'])('keeps choices but no counts for padded %s', async (field) => {
    const { body } = await browse({ ...course, [field]: ` ${course[field]} ` });
    expect(body.data).toEqual({ ...choices, resourceTypes: [], resourceTypeCounts: {} });
  });
});
