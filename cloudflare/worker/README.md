# OpenCult Cloudflare Worker + D1 BYOD Template

Self-hosted Cloudflare Worker + D1 synchronization template for OpenCult.

## Setup

1. Create a D1 database in your own Cloudflare account:
   ```bash
   wrangler d1 create opencult-byod
   ```
2. Copy `wrangler.toml.example` to `wrangler.toml` and insert your `database_id`.
3. Apply the D1 schema:
   ```bash
   wrangler d1 execute opencult-byod --remote --file=../d1/schema.sql
   ```
4. Set a bearer secret on your Worker:
   ```bash
   wrangler secret put OPENCULT_BYOD_TOKEN
   ```
5. Deploy the Worker:
   ```bash
   npm install && npm run deploy
   ```
