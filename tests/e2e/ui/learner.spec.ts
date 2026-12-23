import { APIRequestContext, Page, expect, request as http, test } from '@playwright/test';

const gateway = process.env.GATEWAY ?? 'http://localhost:8080';
const adminEmail = process.env.ADMIN_EMAIL ?? 'admin@lms.test';
const adminPassword = process.env.ADMIN_PASSWORD ?? '';
const run = Date.now();
const title = `UI Journey ${run}`;
const learnerEmail = `ui-learner${run}@lms.test`;
const trainerEmail = `ui-trainer${run}@lms.test`;
const comment = `Clicked through it in a real browser ${run}`;

let api: APIRequestContext;
let courseId = 0;
let lessonId = 0;
let assessmentId = 0;

async function token(email: string, password: string) {
  const response = await api.post('/api/v1/auth/login', { data: { email, password } });
  return (await response.json()).accessToken as string;
}

async function logIn(page: Page, email: string, password: string) {
  await page.goto('/');
  await page.locator('#email').fill(email);
  await page.locator('#password').fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
}

async function logOut(page: Page) {
  await page.evaluate(() => window.localStorage.clear());
}

test.describe.configure({ mode: 'serial' });

test.beforeAll(async () => {
  api = await http.newContext({ baseURL: gateway });
  const admin = await token(adminEmail, adminPassword);
  await api.post('/api/v1/auth/register', {
    headers: { Authorization: `Bearer ${admin}` },
    data: { email: trainerEmail, password: 'Password123', fullName: 'Ui Trainer', requestedRole: 'TRAINER' },
  });
  const trainer = { Authorization: `Bearer ${await token(trainerEmail, 'Password123')}` };
  const course = await api.post('/api/v1/courses', {
    headers: trainer,
    data: { title, description: 'Clicked through by Playwright', category: 'Testing' },
  });
  courseId = (await course.json()).courseId;
  let module = await api.post(`/api/v1/courses/${courseId}/modules`, { headers: trainer, data: { title: 'Basics' } });
  for (let i = 0; i < 30 && module.status() !== 201; i++) {
    await new Promise((resolve) => setTimeout(resolve, 1000));
    module = await api.post(`/api/v1/courses/${courseId}/modules`, { headers: trainer, data: { title: 'Basics' } });
  }
  const moduleId = (await module.json()).id;
  const lesson = await api.post(`/api/v1/modules/${moduleId}/lessons`, {
    headers: trainer,
    data: { title: 'Welcome', type: 'TEXT', contentText: 'Welcome to the course.', required: true },
  });
  lessonId = (await lesson.json()).id;
  const quiz = await api.post(`/api/v1/courses/${courseId}/assessments`, {
    headers: trainer,
    data: {
      moduleId,
      title: 'Quick check',
      passScore: 100,
      published: true,
      questions: [{ text: 'What is two plus two?', options: [{ text: 'Four', correct: true }, { text: 'Five', correct: false }] }],
    },
  });
  assessmentId = (await quiz.json()).assessmentId;
  await api.patch(`/api/v1/courses/${courseId}/publish`, { headers: trainer });
});

test('a visitor is asked to log in before the catalogue', async ({ page }) => {
  await page.goto('/courses');
  await expect(page.getByRole('button', { name: 'Log in' })).toBeVisible({ timeout: 30_000 });
});

test('a learner signs up from the new account page', async ({ page }) => {
  await page.goto('/new-account');
  await page.locator('#fullName').fill('Ui Learner');
  await page.locator('#email').fill(learnerEmail);
  await page.locator('#password').fill('Password123');
  await page.locator('#confirm').fill('Password123');
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page).toHaveURL(/\/learner/, { timeout: 30_000 });
});

test('the learner enrols, finishes the lesson, fails the quiz, passes it and reviews the course', async ({ page }) => {
  await logIn(page, learnerEmail, 'Password123');
  await expect(page).toHaveURL(/\/learner/, { timeout: 30_000 });

  await page.goto('/courses');
  await page.getByLabel('Search courses').fill(title);
  await page.getByText(title).first().click();
  await expect(page).toHaveURL(new RegExp(`/courses/${courseId}`), { timeout: 30_000 });
  await page.goto(`/courses/${courseId}/overview`);
  await page.getByRole('button', { name: 'Enroll in this course' }).click();
  await expect(page.getByRole('link', { name: 'Start learning' })).toBeVisible({ timeout: 45_000 });

  await page.goto(`/courses/${courseId}/lessons/${lessonId}`);
  const progressSaved = page.waitForResponse(
    (r) => r.url().endsWith(`/lessons/${lessonId}/progress`) && r.request().method() === 'PUT' && r.status() === 200,
    { timeout: 20_000 },
  );
  await page.getByRole('button', { name: 'Mark as complete' }).click();
  await progressSaved;

  await page.goto(`/assessments/${assessmentId}`);
  await page.getByLabel('Five', { exact: true }).check();
  await page.getByRole('button', { name: 'Submit answers' }).click();
  await expect(page.getByText('Not passed yet')).toBeVisible({ timeout: 20_000 });
  await page.getByRole('button', { name: /Try again/ }).click();
  await page.getByLabel('Four', { exact: true }).check();
  await page.getByRole('button', { name: 'Submit answers' }).click();
  await expect(page.getByText('You passed!')).toBeVisible({ timeout: 20_000 });

  await expect(async () => {
    await page.goto(`/courses/${courseId}/reviews`);
    await expect(page.getByRole('radiogroup', { name: 'Rating' })).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 60_000 });
  await page.locator('label').filter({ hasText: '5 stars' }).click();
  await page.getByLabel('Your thoughts').fill(comment);
  const reviewSaved = page.waitForResponse(
    (r) => r.url().endsWith('/reviews') && r.request().method() === 'POST' && r.status() === 201,
    { timeout: 20_000 },
  );
  await page.getByRole('button', { name: 'Submit review' }).click();
  await reviewSaved;
});

test('an admin approves the review', async ({ page }) => {
  await logIn(page, adminEmail, adminPassword);
  await expect(page).toHaveURL(/\/admin/, { timeout: 30_000 });
  await page.goto('/admin/reviews');
  const review = page.getByRole('listitem').filter({ hasText: comment });
  await expect(review).toBeVisible({ timeout: 30_000 });
  page.once('dialog', (dialog) => {
    expect(dialog.message()).toMatch(/^Approve .+'s review\?$/);
    void dialog.accept();
  });
  await review.getByRole('button', { name: 'Approve' }).click();
  await expect(page.getByText(/review was approved and is now public/)).toBeVisible({ timeout: 15_000 });
});

test('the learner sees the approval in the inbox', async ({ page }) => {
  await logIn(page, learnerEmail, 'Password123');
  await expect(page).toHaveURL(/\/learner/, { timeout: 30_000 });
  await expect(async () => {
    await page.goto('/inbox');
    await expect(page.getByText('Review approved').first()).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 60_000 });
  await logOut(page);
});

test('the trainer sees the course as published', async ({ page }) => {
  await logIn(page, trainerEmail, 'Password123');
  await expect(page).toHaveURL(/\/trainer/, { timeout: 30_000 });
  await page.goto(`/courses/${courseId}/edit`);
  await expect(page.getByText('Learners can find and enroll in this course.')).toBeVisible({ timeout: 30_000 });
  await expect(page.getByRole('button', { name: 'Archive course' })).toBeVisible();
});
