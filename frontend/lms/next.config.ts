import type { NextConfig } from "next";

// Where the Spring Boot API runs. The browser calls /api/v1/... on this Next.js server,
// and Next.js forwards it there, so there are no CORS issues and one place to change it.
const BACKEND_URL = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  experimental: {
    agentFeedback: true,
  },
  cacheComponents: true,
  partialPrefetching: true,
  // Old URLs from the first version of the app, kept working
  async redirects() {
    return [
      { source: "/course-enroll", destination: "/courses", permanent: false },
      { source: "/admin/manage-users", destination: "/admin/users", permanent: false },
      { source: "/admin/manage-courses", destination: "/admin/courses", permanent: false },
      { source: "/courses/:courseId(\\d+)", destination: "/courses/:courseId/overview", permanent: false },
      { source: "/:userId(\\d+)/home", destination: "/learner", permanent: false },
    ];
  },
  async rewrites() {
    return [
      {
        source: '/api/:path*',
        destination: 'http://api-gateway:8080/api/:path*',
      },
    ];
  },
  output: 'standalone',
};

export default nextConfig;
