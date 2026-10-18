// Gateway base URL, baked in at build time (see .env / Dockerfile)
export const API_URL = process.env.REACT_APP_API_URL || "http://localhost:8181";
