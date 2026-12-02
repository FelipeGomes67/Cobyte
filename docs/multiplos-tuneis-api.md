# Revezamento entre túneis da API

Configure no projeto Vercel do front-end:

```env
VITE_API_URL=https://tunel-a.devtunnels.ms,https://tunel-b.devtunnels.ms
```

Espaços, barras finais, entradas vazias e URLs duplicadas são normalizados. Sem nenhuma URL, o desenvolvimento usa `http://localhost:8080`. Uma única URL é usada diretamente, sem sondagem adicional.

Com duas ou mais URLs, a primeira chamada à API inicia sondagens GET em paralelo para `/api/auth/me`, sem token ou cookies. Cada sondagem tem timeout de 3 segundos com AbortController. A primeira resposta HTTP com status menor que 500, exceto 404, vence: 200, 401 e 403 são suficientes para confirmar disponibilidade. As sondagens restantes são canceladas. Um `/api` já presente no fim da base é preservado sem duplicação.

A escolha é armazenada em `sessionStorage.cobyte_active_api_url` e reutilizada na aba, inclusive após recarregar a página. Chamadas simultâneas compartilham a mesma descoberta. Uma URL que não pertence mais à lista não é aceita do cache. Se todas falharem, a primeira URL é o fallback; ela não é armazenada como vencedora sem confirmação.

Falhas de rede e respostas 502, 503 ou 504 limpam o cache e iniciam nova descoberta. Requisições canceladas e respostas normais de autenticação/validação não provocam essa troca. Consultas GET/HEAD/OPTIONS podem ser repetidas uma vez quando a URL muda. POST/PUT/PATCH/DELETE não são repetidos automaticamente, pois a API pode ter processado a operação antes da falha de comunicação; a próxima chamada já usa a base descoberta.

Os túneis precisam estar acessíveis ao navegador e a API deve permitir a origem exata do front-end no CORS. A descoberta não contorna autenticação do próprio Dev Tunnel ou bloqueios de rede. O cabeçalho de compatibilidade do ngrok continua sendo aplicado somente aos hosts ngrok.

Alterar a lista de `VITE_API_URL` exige um novo build/deploy. Depois de cadastrar todos os endereços, alternar entre eles não exige mudar a configuração da Vercel.
