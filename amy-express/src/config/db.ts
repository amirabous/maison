import mongoose from "mongoose";
import { env } from "./env.js";

// Connects to MongoDB Atlas (in the cloud) using the address saved in .env.
export async function connectDatabase(dbName = env.mongoDbName): Promise<void> {
  if (!env.mongoUri) {
    throw new Error("MONGODB_URI is missing in the .env file");
  }
  await mongoose.connect(env.mongoUri, { dbName });
  console.log(`Connected to MongoDB Atlas (database "${dbName}")`);
}

export async function disconnectDatabase(): Promise<void> {
  await mongoose.disconnect();
}

// readyState 1 means "connected". Anything else means the database is DOWN.
export function databaseStatus(): "UP" | "DOWN" {
  return mongoose.connection.readyState === 1 ? "UP" : "DOWN";
}
