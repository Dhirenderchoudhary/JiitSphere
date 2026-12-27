const request = require('supertest');
const app = require('../../app');
const { sign } = require('../../utils/token');
const { createOrUpdateSession } = require('../../services/ownPortalSdk');
const { restoreRelaySession } = require('../../services/portalRelayService');
const { PortalClient } = require('../../services/portalClient');

afterEach(() => jest.restoreAllMocks());

it('reads components only for the first matching subject on a daily cache miss', async () => {
  const userId = 'attendance-student';
  const relaySessionId = 'attendance-session';
  restoreRelaySession(relaySessionId, userId, {
    regdata: { userid: userId, instituteid: 'JIIT', clientid: 'JIIT' },
  });
  const rows = [
    { subjectcode: 'cs', totalclasses: 5, attendedclasses: 4 },
    { subject_code: ' CS ', subject_id: 'first', tsubjectcomponentid: 'tutorial' },
    { subjectcode: 'CS', subjectid: 'second' },
  ];
  const readLecture = jest.fn(() => 'lecture');
  rows.forEach((row) => Object.defineProperty(row, 'LsubjectComponentId', { get: readLecture }));
  createOrUpdateSession({
    ownerId: userId,
    userId,
    relaySessionId,
    dataset: {
      semesters: [{ registration_id: 'R', registration_code: '2026ODDSEM' }],
      attendanceHeaders: [{ stynumber: 7 }],
      attendanceData: { R: { studentattendancelist: rows } },
    },
  });
  const post = jest.spyOn(PortalClient.prototype, 'post').mockResolvedValue({
    studentAttdsummarylist: [{ present: 'Present', classtype: 'Regular' }],
  });
  const token = sign({ userId }, process.env.AUTH_SECRET);
  const counts = () =>
    request(app)
      .get('/api/v1/portal/sdk/attendance/counts?semester=R')
      .set('Authorization', `Bearer ${token}`)
      .expect(200);

  const cold = await counts();
  const warm = await counts();
  expect(cold.body.data.counts).toEqual({
    cs: { attended: 4, total: 5, source: 'direct' },
    CS: { attended: 1, total: 1, source: 'daily', message: '' },
  });
  expect(warm.body).toEqual(cold.body);
  expect(post).toHaveBeenCalledTimes(1);
  expect(post.mock.calls[0][1]).toMatchObject({
    subjectid: 'first',
    subjectcode: ' CS ',
    cmpidkey: [{ subjectcomponentid: 'lecture' }, { subjectcomponentid: 'tutorial' }],
  });
  expect(readLecture).toHaveBeenCalledTimes(1);
});
