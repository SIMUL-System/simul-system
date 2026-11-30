# SIMUL — front-end

React 19 + Vite 8. Visão geral do projeto no [README principal](../README.md); rotas,
camada de serviços e acessibilidade em [docs/arquitetura.md](../docs/arquitetura.md#5-front-end).

```bash
npm ci
npm run dev      # http://localhost:5173 (o Vite encaminha /api para http://localhost:8080)
npm run lint
npm run build
```

Regra do projeto: chamadas à API só pela camada `src/services/`, usando `apiRequest` de `services/api.js`.
