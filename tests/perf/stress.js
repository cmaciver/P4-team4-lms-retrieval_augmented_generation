import http from 'k6/http';
import { check } from 'k6';

const GATEWAY = __ENV.GATEWAY || 'http://localhost:8080';

export const options = {
  scenarios: {
    twice_the_load: { executor: 'constant-arrival-rate', rate: 400, timeUnit: '1s', duration: '1m', preAllocatedVUs: 200, maxVUs: 400 },
  },
  thresholds: {
    http_req_duration: ['p(95)<1000'],
    checks: ['rate>0.99'],
  },
};

export default function () {
  const response = http.get(`${GATEWAY}/api/v1/courses?page=0&size=10`);
  check(response, { 'answered or shed quickly': (r) => [200, 429, 503].includes(r.status) });
}
