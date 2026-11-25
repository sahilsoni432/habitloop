# HabitLoop frontend

The frontend is a SvelteKit 2 application using Svelte 5, strict TypeScript,
`adapter-node`, and Lit 3 web components. Use Node.js 24 or newer.

## Development

```sh
npm install
npm run dev
```

Server-side API requests use `API_BASE_URL`, defaulting to
`http://localhost:8080`. Authentication tokens are stored in the `hl_token`
httpOnly cookie and are only forwarded by the server.

## Validation and build

```sh
npm run check
npm run build
npm test
```
