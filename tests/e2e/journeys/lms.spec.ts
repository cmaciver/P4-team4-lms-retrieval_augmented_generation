import { APIRequestContext, expect, test } from '@playwright/test';

const adminEmail = process.env.ADMIN_EMAIL ?? 'admin@lms.test';
const adminPassword = process.env.ADMIN_PASSWORD ?? '';
const run = Date.now();
const trainerEmail = `trainer${run}@lms.test`;
const learnerEmail = `learner${run}@lms.test`;

let admin = '';
let trainer = '';
let learner = '';
let courseId = 0;
let enrollmentId = 0;
let reviewId = 0;

const auth = (token: string) => ({ Authorization: `Bearer ${token}` });

async function login(request: APIRequestContext, email: string, password: string) {
  const response = await request.post('/api/v1/auth/login', { data: { email, password } });
  expect(response.status()).toBe(200);
  return (await response.json()).accessToken as string;
}

async function eventually<T>(read: () => Promise<T>, done: (value: T) => boolean): Promise<T> {
  for (let i = 0; i < 30; i++) {
    const value = await read();
    if (done(value)) return value;
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  return read();
}

test.describe.configure({ mode: 'serial' });

test('a visitor browses the catalogue', async ({ request }) => {
  const response = await request.get('/api/v1/courses?page=0&size=5');
  expect(response.status()).toBe(200);
  expect(await response.json()).toHaveProperty('content');
  expect((await request.get('/api/v1/users/me')).status()).toBe(401);
});

test('a learner signs up and sees their profile', async ({ request }) => {
  admin = await login(request, adminEmail, adminPassword);
  const signUp = await request.post('/api/v1/auth/register', {
    data: { email: learnerEmail, password: 'Password123', fullName: 'Journey Learner' },
  });
  expect(signUp.status()).toBe(201);
  learner = await login(request, learnerEmail, 'Password123');

  const me = await request.get('/api/v1/users/me', { headers: auth(learner) });
  expect((await me.json()).roles).toEqual(['LEARNER']);
});

test('a trainer builds and publishes a course', async ({ request }) => {
  const created = await request.post('/api/v1/auth/register', {
    headers: auth(admin),
    data: { email: trainerEmail, password: 'Password123', fullName: 'Journey Trainer', requestedRole: 'TRAINER' },
  });
  expect(created.status()).toBe(201);
  trainer = await login(request, trainerEmail, 'Password123');

  const course = await request.post('/api/v1/courses', {
    headers: auth(trainer),
    data: { title: `Journey ${run}`, description: 'Built by Playwright', category: 'Testing' },
  });
  expect(course.status()).toBe(201);
  courseId = (await course.json()).courseId;

  const module = await eventually(
    () => request.post(`/api/v1/courses/${courseId}/modules`, { headers: auth(trainer), data: { title: 'Basics' } }),
    (response) => response.status() === 201,
  );
  const moduleId = (await module.json()).id;
  const lesson = await request.post(`/api/v1/modules/${moduleId}/lessons`, {
    headers: auth(trainer),
    data: { title: 'Welcome', type: 'TEXT', contentText: 'Welcome to the course.', required: true },
  });
  expect(lesson.status()).toBe(201);

  expect((await request.patch(`/api/v1/courses/${courseId}/publish`, { headers: auth(trainer) })).status()).toBe(200);
  const found = await request.get(`/api/v1/courses?q=Journey%20${run}`);
  expect(JSON.stringify(await found.json())).toContain(`${courseId}`);
});

test('a learner enrols and finishes the course', async ({ request }) => {
  const enrol = await request.post(`/api/v1/courses/${courseId}/enrollments`, { headers: auth(learner) });
  expect(enrol.status()).toBe(202);
  enrollmentId = (await enrol.json()).enrollmentId;

  const confirmed = await eventually(
    async () => (await request.get(`/api/v1/enrollments/${enrollmentId}`, { headers: auth(learner) })).json(),
    (body) => body.status === 'CONFIRMED',
  );
  expect(confirmed.status).toBe('CONFIRMED');

  const outline = await eventually(
    async () => request.get(`/api/v1/courses/${courseId}/content`, { headers: auth(learner) }),
    (response) => response.status() === 200,
  );
  const lessonId = (await outline.json()).modules[0].lessons[0].id;
  const progress = await eventually(
    () => request.put(`/api/v1/lessons/${lessonId}/progress`, { headers: auth(learner), data: { status: 'COMPLETED' } }),
    (response) => response.status() === 200,
  );
  expect(progress.status()).toBe(200);

  const done = await eventually(
    async () => (await request.get(`/api/v1/enrollments/${enrollmentId}`, { headers: auth(learner) })).json(),
    (body) => body.status === 'COMPLETED',
  );
  expect(done.status).toBe('COMPLETED');
});

test('the learner reviews it and an admin approves', async ({ request }) => {
  const review = await eventually(
    () => request.post(`/api/v1/enrollments/${enrollmentId}/reviews`, {
      headers: auth(learner),
      data: { rating: 5, comment: 'Short and clear course' },
    }),
    (response) => response.status() === 201,
  );
  expect(review.status()).toBe(201);
  reviewId = (await review.json()).reviewId;

  const moderated = await request.patch(`/api/v1/admin/reviews/${reviewId}/moderation`, {
    headers: auth(admin),
    data: { decision: 'APPROVED' },
  });
  expect(moderated.status()).toBe(200);

  const rating = await eventually(
    async () => (await request.get(`/api/v1/courses/${courseId}/rating-summary`)).json(),
    (body) => body.totalReviews === 1,
  );
  expect(rating.averageRating).toBe(5);
});

test('notifications arrive and the admin sees the dashboard', async ({ request }) => {
  const inbox = await eventually(
    async () => (await request.get('/api/v1/notifications', { headers: auth(learner) })).json(),
    (body) => body.content.some((n: { type: string }) => n.type === 'REVIEW_APPROVED'),
  );
  const types = inbox.content.map((n: { type: string }) => n.type);
  expect(types).toEqual(expect.arrayContaining(['ENROLLED', 'COURSE_COMPLETED', 'REVIEW_APPROVED']));

  expect((await request.get('/api/v1/admin/reports/summary', { headers: auth(admin) })).status()).toBe(200);
  expect((await request.get('/api/v1/admin/reports/summary', { headers: auth(learner) })).status()).toBe(403);
});
