import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Tests run in US Central time (where the users are), so date bugs that only show up
// west of UTC fail here too, not just in the browser
process.env.TZ = "America/Chicago";

export default defineConfig({
  plugins: [react()],
  // Keycloak's caregiver-ui-client only allows redirects to localhost:3001
  server: { port: 3001, strictPort: true },
  preview: { port: 3001, strictPort: true },
  test: {
    environment: "jsdom",
    globals: true,
    setupFiles: "./src/setupTests.js",
  },
});
