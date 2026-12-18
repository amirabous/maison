// Runs before the tests: load .env, then override a few settings just for testing.
try {
  process.loadEnvFile("../.env");
} catch {
  // no .env file: MONGODB_URI must come from the environment
}
process.env.NODE_ENV = "test";
process.env.ADMIN_EMAILS = "admin@test.amy";
process.env.MONGODB_DB = "amy_test"; // never touch the real "amy" database
