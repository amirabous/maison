/** Mirrors GET /api/v1/health from the Express API (amy-express/src/app.ts). */
export interface HealthResponse {
  status: 'UP' | 'DOWN';
  database: 'UP' | 'DOWN';
  timestamp: string;
}
