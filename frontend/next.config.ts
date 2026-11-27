import type { NextConfig } from "next";

// The browser only talks to Next.js (localhost:3000). Next forwards every /api/* call to the
// Spring Boot backend, so the browser never makes a cross-origin request and we need no CORS setup.
const backend = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  // Produces .next/standalone: a minimal server.js + only the node_modules it needs (small Docker image).
  output: "standalone",
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backend}/api/:path*` }];
  },
};

export default nextConfig;
