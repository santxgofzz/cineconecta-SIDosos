import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

function bypassHtmlGet(req) {
  if (req.method === 'GET' || (req.headers.accept && req.headers.accept.includes('text/html'))) {
    return '/index.html';
  }
  return null;
}

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/login': {
        target: 'http://localhost:8080',
        bypass: bypassHtmlGet,
      },
      '/logout': {
        target: 'http://localhost:8080',
        bypass: bypassHtmlGet,
      },
    },
  },
});
