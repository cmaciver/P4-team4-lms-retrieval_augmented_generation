import http from 'k6/http';
import { check, sleep } from 'k6';

const GATEWAY = __ENV.GATEWAY || 'http://localhost:8080';
const USERS = 100;
const JSON_BODY = { 'Content-Type': 'application/json' };

export const options = {
  setupTimeout: '12m',
  stages: [
    { duration: '30s', target: USERS },
    { duration: '2m', target: USERS },
    { duration: '15s', target: 0 },
  ],
  thresholds: {
    'http_req_duration{kind:read}': ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

function auth(path, body) {
  for (;;) {
    const response = http.post(`${GATEWAY}/api/v1/auth/${path}`, JSON.stringify(body), {
      headers: JSON_BODY,
      tags: { kind: 'setup' },
      responseCallback: http.expectedStatuses(200, 201, 429),
    });
    if (response.status !== 429) {
      return response;
    }
    sleep(Number(response.headers['Retry-After'] || 5));
  }
}

export function setup() {
  const run = Date.now();
  const tokens = [];
  for (let i = 0; i < USERS; i++) {
    const email = `load${run}u${i}@lms.test`;
    auth('register', { email, password: 'Password123', fullName: `Load User ${i}` });
    tokens.push(auth('login', { email, password: 'Password123' }).json('accessToken'));
  }
  return tokens;
}

export default function (tokens) {
  const read = { headers: { Authorization: `Bearer ${tokens[(__VU - 1) % tokens.length]}` }, tags: { kind: 'read' } };
  const list = http.get(`${GATEWAY}/api/v1/courses?page=0&size=10`, read);
  check(list, { 'catalogue 200': (r) => r.status === 200 });

  const courses = list.status === 200 ? list.json('content') : [];
  if (courses.length > 0) {
    const id = courses[Math.floor(Math.random() * courses.length)].courseId;
    check(http.get(`${GATEWAY}/api/v1/courses/${id}`, read), { 'course 200': (r) => r.status === 200 });
    check(http.get(`${GATEWAY}/api/v1/courses/${id}/reviews`, read), { 'reviews 200': (r) => r.status === 200 });
  }
  sleep(2);
}
