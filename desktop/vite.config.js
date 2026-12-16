import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { resolve } from "node:path";

// `vite build` makes the Windows app (Electron). `vite build --mode web` makes the web version
// (installable PWA for iPhone, Android and browsers): same code, plus the tags below. Its security
// headers are set by the web host (vercel.json), so the Electron-only CSP tag is taken out.
const WEB_TAGS = `
    <link rel="manifest" href="/manifest.webmanifest" />
    <meta name="theme-color" content="#1E6FD9" media="(prefers-color-scheme: light)" />
    <meta name="theme-color" content="#13161C" media="(prefers-color-scheme: dark)" />
    <meta name="apple-mobile-web-app-capable" content="yes" />
    <meta name="mobile-web-app-capable" content="yes" />
    <meta name="apple-mobile-web-app-status-bar-style" content="default" />
    <meta name="apple-mobile-web-app-title" content="Chat App" />
    <meta name="format-detection" content="telephone=no" />
    <link rel="apple-touch-icon" href="/icons/apple-touch-icon.png" />
    <meta name="description" content="Chat App: messages, photos, voice notes and calls with your friends." />`;

function webPage() {
  return {
    name: "chatapp-web-page",
    transformIndexHtml(html) {
      return html
        .replace(/\s*<meta http-equiv="Content-Security-Policy"[^>]*>/, "")
        .replace('content="width=device-width, initial-scale=1.0"', 'content="width=device-width, initial-scale=1, viewport-fit=cover, interactive-widget=resizes-content"')
        .replace("</title>", `</title>${WEB_TAGS}`);
    },
  };
}

export default defineConfig(({ mode }) => {
  const web = mode === "web";
  return {
    plugins: [react(), ...(web ? [webPage()] : [])],
    base: "/",
    build: {
      outDir: web ? "dist-web" : "dist",
      emptyOutDir: true,
      chunkSizeWarningLimit: 2000,
      rollupOptions: {
        input: web
          ? { main: resolve(__dirname, "index.html") }
          : { main: resolve(__dirname, "index.html"), signin: resolve(__dirname, "signin.html") },
      },
    },
    server: { port: 47312, strictPort: true },
  };
});
