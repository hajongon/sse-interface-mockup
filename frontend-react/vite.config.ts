import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Minimal Vite setup for the demo frontend.
export default defineConfig({
  plugins: [react()],
});
