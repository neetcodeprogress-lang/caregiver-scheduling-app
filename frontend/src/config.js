// Gateway base URL, baked in at build time (see .env / Dockerfile)
export const API_URL = import.meta.env.VITE_API_URL || "http://localhost:8181";
