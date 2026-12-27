const request = require('supertest');
const app = require('../../app');
const Material = require('../../models/Material');
const { sign } = require('../../utils/token');

const token = sign({ role: 'superadmin' }, process.env.AUTH_SECRET);
const analytics = () =>
  request(app).get('/api/v1/superadmin/analytics').set('Authorization', `Bearer ${token}`);

describe('GET /api/v1/superadmin/analytics', () => {
  afterEach(() => jest.restoreAllMocks());

  it('keeps the snapshot and returns empty breakdowns when there are no materials', async () => {
    await request(app).post('/api/v1/track').send({ page: '/study-material' }).expect(204);

    const { body } = await analytics().expect(200);
    expect(body.success).toBe(true);
    expect(body.data.pv.totalViews).toBe(1);
    expect(body.data.materials).toEqual({ total: 0, byDegree: [], byType: [] });
  });

  it('counts published and unpublished materials by degree and resource type', async () => {
    const material = {
      title: 'Math',
      branch: 'CSE',
      year: 1,
      semester: 1,
      subject: 'Math',
      fileType: 'pdf',
      fileSizeBytes: 1024,
      fileUrl: 'https://example.com/math.pdf',
    };
    await Material.create([
      { ...material, degree: 'BTech', resourceType: 'Lectures', s3Key: 'lecture1.pdf' },
      { ...material, degree: 'BTech', resourceType: 'Lectures', s3Key: 'lecture2.pdf' },
      { ...material, degree: 'BTech', resourceType: 'Slides', s3Key: 'slides.pdf' },
      {
        ...material,
        degree: 'MTech',
        resourceType: 'Slides',
        s3Key: 'draft.pdf',
        isPublished: false,
      },
    ]);

    const { body } = await analytics().expect(200);
    const { total, byDegree, byType } = body.data.materials;
    expect(total).toBe(4);
    expect(byDegree).toIncludeSameMembers([
      { name: 'BTech', count: 3 },
      { name: 'MTech', count: 1 },
    ]);
    expect(byType).toIncludeSameMembers([
      { name: 'Lectures', count: 2 },
      { name: 'Slides', count: 2 },
    ]);
  });

  it('forwards aggregation failures to the error handler', async () => {
    jest.spyOn(Material, 'aggregate').mockRejectedValueOnce(new Error('Database unavailable'));

    const { body } = await analytics().expect(500);
    expect(body).toEqual({ success: false, message: 'Database unavailable' });
  });
});
