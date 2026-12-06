import { defineConfig } from "vite";
import fs from "node:fs";
import path from "node:path";

function jarvisZipDownloadPlugin() {
  return {
    name: "jarvis-zip-download",
    configureServer(server) {
      server.middlewares.use("/download-jarvis-zip", (req, res) => {
        const zipFile = path.resolve(process.cwd(), "public/jarvis-ai-standalone.zip");
        if (!fs.existsSync(zipFile)) {
          res.statusCode = 404;
          res.end("ZIP file not found");
          return;
        }
        const stat = fs.statSync(zipFile);
        res.writeHead(200, {
          "Content-Type": "application/zip",
          "Content-Length": stat.size,
          "Content-Disposition": 'attachment; filename="jarvis-ai-project.zip"',
          "Cache-Control": "no-store",
        });
        fs.createReadStream(zipFile).pipe(res);
      });
    },
  };
}

export default defineConfig({
  plugins: [jarvisZipDownloadPlugin()],
  server: {
    host: "0.0.0.0",
    port: 5174,
    allowedHosts: true,
  },
  preview: {
    host: "0.0.0.0",
    port: 5174,
    allowedHosts: true,
  },
});
