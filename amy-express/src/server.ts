import { createApp } from "./app.js";
import { keepHomeListsWarm } from "./common/public-cache.js";
import { connectDatabase } from "./config/db.js";
import { env } from "./config/env.js";
import { warmImageCache } from "./modules/files/file.storage.js";

// Starting point of the backend: connect to MongoDB, then open port 8090.
async function main() {
  try {
    await connectDatabase();
    void warmImageCache().catch((e) => console.error("Photo cache:", (e as Error).message));
  } catch (error) {
    // Keep the server up so /health can show "database: DOWN" instead of crashing.
    console.error("Could not connect to MongoDB:", (error as Error).message);
  }
  createApp().listen(env.port, () => {
    console.log(`Amy API running on http://localhost:${env.port}`);
    keepHomeListsWarm(env.port);
  });
}

main();
