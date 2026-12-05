# SIMUL — Execução local, testes e deploy

Como rodar o sistema na sua máquina, os testes e o CI, a publicação na Render, todas as variáveis de ambiente e os problemas mais comuns.

> Parte da documentação do SIMUL. Visão geral e como rodar: [README](../README.md).

---

## 1. Executando localmente

### 1.1 Pré-requisitos

- Git, **JDK 21**, **Node 22** (o Vite exige Node ^20.19 ou ≥ 22.12) e **PostgreSQL**.
- Recomendados: VS Code e pgAdmin.

### 1.2 Banco

```sql
CREATE DATABASE simul;
```

O Flyway cria as tabelas e carrega os dados na primeira execução do back-end.

### 1.3 Segredos de desenvolvimento

**JWT_SECRET** (Base64, mínimo 256 bits):

```powershell
# PowerShell (Windows)
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
[Convert]::ToBase64String($bytes)
```

```bash
# Linux/macOS
openssl rand -base64 32
```

**SIMUL_DADOS_CHAVE** (32 bytes em Base64, protege os e-mails no banco): gere com os mesmos comandos do `JWT_SECRET`, mas use **outro valor**. Guarde uma cópia em lugar seguro: se a chave for perdida, os e-mails gravados não podem mais ser lidos (e ninguém consegue entrar). Use a mesma chave no computador onde o banco foi criado; outra chave não decifra os e-mails já gravados.

**Chaves VAPID** (Web Push, **opcional**: sem elas o sistema funciona só com o lembrete por e-mail):

```bash
npx web-push generate-vapid-keys
```

O pacote `web-push` só é usado para gerar as chaves; ele não entra nas dependências do projeto. Nunca publique a chave privada.

**E-mail local:** use um SMTP de desenvolvimento (Gmail com senha de aplicativo, Mailtrap etc.). No docker-compose (1.6) o Mailpit já faz esse papel e mostra os e-mails em `localhost:8025`.

### 1.4 Variáveis do back-end

O back-end lê **variáveis de ambiente** (não carrega `.env`). PowerShell:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/simul"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="<senha do postgres>"
$env:JWT_SECRET="<JWT_SECRET>"
$env:SIMUL_DADOS_CHAVE="<SIMUL_DADOS_CHAVE>"
$env:SMTP_HOST="smtp.gmail.com"
$env:SMTP_PORT="587"
$env:SMTP_USERNAME="<usuario>"
$env:SMTP_PASSWORD="<senha de aplicativo>"
$env:SMTP_FROM="<remetente>"
$env:NOTIFICACAO_SCHEDULER_ENABLED="true"
# Opcional (notificação do navegador):
$env:WEB_PUSH_VAPID_PUBLIC_KEY="<chave pública>"
$env:WEB_PUSH_VAPID_PRIVATE_KEY="<chave privada>"
$env:WEB_PUSH_VAPID_SUBJECT="mailto:<seu e-mail>"
```

Linux/macOS: as mesmas variáveis com `export NOME="valor"`. Os demais valores têm padrão adequado para uso local (ver a seção 4).

### 1.5 Subir

```bash
# Terminal 1 — back-end (http://localhost:8080)
cd backend
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run

# Terminal 2 — front-end (http://localhost:5173)
cd frontend
npm ci
npm run dev
```

O Vite encaminha `/api` para `http://localhost:8080`, então **não é preciso** criar `.env.local` no front. Ordem: PostgreSQL → back-end → front-end → navegador.

### 1.6 Tudo em contêineres (docker-compose)

Com o Docker instalado, um comando sobe banco, back-end, front-end e um servidor de e-mail de teste:

```bash
cp .env.example .env          # Windows: copy .env.example .env  — preencha JWT_SECRET e SIMUL_DADOS_CHAVE
docker compose up --build
```

| Serviço | Endereço |
|---|---|
| Site | http://localhost:3000 |
| API (saúde) | http://localhost:8080/actuator/health |
| E-mails enviados (Mailpit) | http://localhost:8025 |
| PostgreSQL | `localhost:5432`, usuário e senha `simul` |

Os health checks garantem a ordem: banco pronto → back-end saudável → front-end. O Nginx do front encaminha `/api` para o back-end, como a Render faz em produção. Para apagar o banco do compose: `docker compose down -v`.

### 1.7 Atalho de desenvolvimento

Sem e-mail configurado, dá para liberar uma conta manualmente (nunca em produção):

```sql
UPDATE usuarios SET email_verificado = TRUE WHERE email = 'pessoa@exemplo.com';
```

---

## 2. Testes e integração contínua

### 2.1 Back-end

46 classes de teste (JUnit 5 + Mockito), com 251 métodos de teste (7 deles parametrizados, que rodam com vários valores): 39 classes unitárias, 5 de integração com o PostgreSQL (tag `integracao`) e 2 de sistema, que percorrem a jornada completa do morador e do administrador (tag `sistema`). Cobrem:

- cálculo e decisão do lembrete (inclusive a janela de recuperação de minutos perdidos), histórico, deduplicação, reservas abandonadas, novas tentativas (e-mail e Web Push) e agendador;
- cronogramas (semana por turno, alteração em massa, validação), rotas, áreas, geometria GeoJSON, cidades e a carga da V5;
- usuários, login com limite de tentativas, senha acima de 72 bytes, confirmação de e-mail, recuperação de senha, JWT e criptografia do e-mail;
- privacidade (cópia dos dados e exclusão), "Quem somos" (imagens, links) e o envio por SMTP (inclusive uma conversa SMTP real com um servidor aberto no próprio teste);
- segurança HTTP (401/403, perfis, escrita administrativa bloqueada), endereço do Web Push (proteção contra SSRF), CORS e o formato ProblemDetail.

```bash
cd backend
./mvnw clean test        # esperado: BUILD SUCCESS, Failures: 0, Errors: 0
```

O teste de contexto (`ContextoEMigracoesTest`) sobe a aplicação inteira: roda as migrations V1–V6 do zero e confere as entidades contra o banco. Precisa de um PostgreSQL e das variáveis de ambiente, como no CI.

### 2.2 Front-end

```bash
cd frontend
npm run lint
npm run build
```

### 2.3 GitHub Actions

`.github/workflows/ci.yml` roda em todo push e pull request para a `main`:

| Job | O que faz |
|---|---|
| Back-end | PostgreSQL 16 temporário, `JWT_SECRET`, `SIMUL_DADOS_CHAVE` e chaves VAPID descartáveis, `./mvnw clean test` |
| Front-end | `npm ci`, `npm run lint`, `npm run build` |

Nenhum segredo real é usado no CI.

---

## 3. Deploy na Render

### 3.0 Blueprint (infraestrutura como código)

O [`render.yaml`](../render.yaml) descreve o banco, o back-end e o front-end com todas as configurações abaixo (Docker, health check, deploy só depois do CI, rewrite do SPA, cabeçalhos de segurança e variáveis). Para recriar o ambiente do zero: **Render → New → Blueprint →** este repositório. A Render pede os valores marcados com `sync: false` (segredos e URLs); `JWT_SECRET` é gerado por ela. Os serviços que já existem continuam funcionando com a configuração manual das seções seguintes.

### 3.1 Back-end (Web Service)

| Configuração | Valor |
|---|---|
| Root Directory | `backend` |
| Runtime | Docker (usa o `backend/Dockerfile`) |
| Health Check Path | `/actuator/health` (confere também o banco; `/api/status` continua para o ping externo) |
| Auto-Deploy | **After CI Checks Pass** (só publica se o CI passar) |

O Dockerfile compila com JDK 21, executa com JRE 21 **sem root**, limita o heap (`-XX:MaxRAMPercentage=70`, porque a instância gratuita tem 512 MB) e fixa o fuso da JVM em `SIMUL_TIME_ZONE` (padrão `America/Sao_Paulo`), para que as datas de criação gravadas no banco fiquem no mesmo fuso dos horários de coleta.

Cadastre as variáveis da seção 4. **Checklist do deploy:**

- [ ] `NOTIFICACAO_SCHEDULER_ENABLED=true` (sem ela nenhum lembrete sai; o log avisa);
- [ ] `SIMUL_DADOS_CHAVE` cadastrada **antes** do primeiro deploy e guardada em local seguro;
- [ ] variáveis `SMTP_*` e `SMTP_FROM` (3.3);
- [ ] `SIMUL_FRONTEND_URL` e `SIMUL_CORS_ALLOWED_ORIGINS` com a URL do site;
- [ ] (opcional) as três `WEB_PUSH_VAPID_*`, para a notificação do navegador;
- [ ] depois do primeiro deploy, **trocar a senha da conta administrativa** pelo "Esqueci minha senha";
- [ ] ping externo a cada 10 minutos (3.4).

**Recriar o banco da Render** (uma vez, depois da consolidação das migrations): no painel do PostgreSQL da Render, abra **Connect → PSQL Command**, conecte e rode:

```sql
DROP SCHEMA public CASCADE;
CREATE SCHEMA public;
```

Isso apaga todas as tabelas e o histórico do Flyway. No próximo deploy, o Flyway recria o esquema (V1–V5) e a conta administrativa (V6).

Cadastre `SIMUL_DADOS_CHAVE` no Render **antes do primeiro deploy**: sem ela o serviço não sobe, e a V6 usa essa chave para gravar o e-mail cifrado da conta administrativa. Depois disso, a chave não pode mais mudar (os e-mails gravados só abrem com ela).

### 3.2 Front-end (Static Site)

| Configuração | Valor |
|---|---|
| Root Directory | `frontend` |
| Build Command | `npm ci && npm run build` |
| Publish Directory | `dist` |
| Variável | `VITE_API_URL=https://<back-end>.onrender.com` |
| **Redirects/Rewrites** | Source `/*` → Destination `/index.html` → Action **Rewrite** |

- **Rewrite obrigatório:** sem ele, abrir `/login` direto ou recarregar uma página interna mostra "Not Found". A regra só vale quando não existe arquivo no caminho, então CSS, JS e imagens continuam normais.
- **`VITE_API_URL`:** entra no JavaScript no momento do build. Depois de alterá-la, faça **Save, rebuild, and deploy**.

### 3.3 E-mail na Render (SMTP)

O SIMUL envia e-mail por **SMTP** (variáveis `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` e `SMTP_FROM`; com Gmail, use uma senha de aplicativo).

**Limitação do plano gratuito:** desde setembro de 2025, os web services **gratuitos** da Render **bloqueiam as portas SMTP** (25, 465 e 587). No plano gratuito, a conexão SMTP esgota o tempo (10 s) e o sistema responde 503 "E-mail não enviado"; os lembretes ficam como FALHA e entram nas novas tentativas. O envio funciona:

- localmente e no docker-compose (Mailpit);
- na Render, num plano pago (portas 465 e 587 liberadas).

O Web Push não usa SMTP e funciona no plano gratuito.

### 3.4 Manter o servidor acordado

O web service gratuito para depois de 15 minutos sem acesso. Enquanto dorme, **o agendador dos lembretes também para**. Cadastre um ping gratuito (cron-job.org ou UptimeRobot) fazendo `GET https://<back-end>.onrender.com/api/status` **a cada 10 minutos**. Um único serviço ligado o mês todo cabe nas horas gratuitas.

### 3.5 Banco gratuito

O PostgreSQL gratuito da Render tem **prazo de expiração** e não tem backup automático. O backup diário está em [banco.md](banco.md#5-backup-e-restauração): cadastre os segredos `RENDER_DB_URL` e `BACKUP_PASSPHRASE` no GitHub e rode o workflow uma vez para conferir.

---

## 4. Variáveis de ambiente

### 4.1 Back-end

| Variável | Obrigatória | Padrão | Uso |
|---|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | sim | — | Conexão com o PostgreSQL. Sem `DB_URL`, a URL é montada com `DB_HOST`, `DB_PORT` (5432) e `DB_NAME` (simul), como fazem o `render.yaml` e o docker-compose |
| `JWT_SECRET` | sim | — | Chave HS256 em Base64 (≥ 256 bits) |
| `SIMUL_DADOS_CHAVE` | sim | — | Chave (32 bytes em Base64) da criptografia dos e-mails. Nunca troque depois de criar o banco |
| `JWT_EXPIRATION_SECONDS` | não | `3600` | Validade do token |
| `SMTP_FROM` | sim | — | Remetente dos e-mails |
| `SMTP_HOST`, `SMTP_USERNAME`, `SMTP_PASSWORD` | sim, para enviar e-mail | vazio | Servidor SMTP (sem eles a aplicação sobe, mas o envio falha com 503) |
| `SMTP_PORT` | não | `587` | Porta SMTP |
| `WEB_PUSH_VAPID_PUBLIC_KEY`, `WEB_PUSH_VAPID_PRIVATE_KEY`, `WEB_PUSH_VAPID_SUBJECT` | não | vazio | Web Push. Com as três preenchidas, a notificação do navegador fica disponível; sem elas, só o e-mail |
| `NOTIFICACAO_SCHEDULER_ENABLED` | não (produção: **sim**) | `false` | Liga o envio automático de lembretes |
| `NOTIFICACAO_SCHEDULER_CRON` | não | `0 * * * * *` | Frequência do ciclo |
| `NOTIFICACAO_JANELA_RECUPERACAO_MINUTOS` | não | `15` | Minutos para trás em que um lembrete de minuto não processado ainda é enviado |
| `SIMUL_TIME_ZONE` | não | `America/Sao_Paulo` | Fuso dos horários de coleta e da JVM no container |
| `SIMUL_CORS_ALLOWED_ORIGINS` | não | `http://localhost:5173` | Origens do front (separadas por vírgula) |
| `SIMUL_FRONTEND_URL` | não | `http://localhost:5173` | Base dos links enviados por e-mail |
| `EMAIL_VERIFICATION_EXPIRATION_HOURS` | não | `24` | Validade do link de confirmação |
| `PASSWORD_RECOVERY_EXPIRATION_MINUTES` | não | `60` | Validade do link de recuperação |
| `PORT` | não | `8080` | Porta HTTP (a Render define) |

### 4.2 Front-end

| Variável | Quando | Uso |
|---|---|---|
| `VITE_API_URL` | produção (build) | URL pública do back-end. Localmente não é necessária. |

---

## 5. Problemas comuns

| Sintoma | Causa e solução |
|---|---|
| `JWT_SECRET deve estar em Base64 válido` / `pelo menos 256 bits` | Gere de novo com os comandos de 1.3. |
| "Notificações do navegador desligadas no servidor" em Meus lembretes | Faltam as três variáveis `WEB_PUSH_VAPID_*` (são opcionais). Cadastre-as e reinicie o back-end. |
| Login responde 429 "Muitas tentativas" | Foram 5 senhas erradas em 15 minutos para aquele e-mail. Espere 15 minutos ou use "Esqueci minha senha". Reiniciar o back-end também zera a contagem. |
| `Migration checksum mismatch for migration version N` | Uma migration já aplicada foi editada. Volte o arquivo ao conteúdo original (`git log` / `git checkout <commit> -- <arquivo>`) e crie uma migration nova para a mudança. Use `flyway repair` só se a alteração foi apenas de comentário/formatação e a equipe concordar. |
| `Validate failed: Migrations have failed validation` / `Detected applied migration not resolved locally` | O banco foi criado com as migrations antigas (V1–V26), antes da consolidação. Recrie o banco uma vez: localmente `DROP DATABASE simul; CREATE DATABASE simul;`; na Render, apague as tabelas (ver 3.1) ou crie um banco novo. O Flyway recria tudo na próxima subida. |
| `password authentication failed` / `Connection refused` | Confira `DB_*` e se o PostgreSQL está rodando. |
| E-mail não chega e o console mostra 503 "E-mail não enviado" | Na Render gratuita, as portas SMTP são bloqueadas (3.3). Localmente, confira as variáveis `SMTP_*` e a senha de aplicativo. Olhe também a caixa de spam. |
| "Not Found" ao abrir `/login` direto ou ao recarregar | Falta o rewrite do Static Site (3.2). |
| Primeira requisição demora quase 1 minuto | Servidor gratuito acordando; configure o ping (3.4). |
| "Sessão encerrada" na tela de login | O JWT venceu (1 hora); entre de novo. |
| Cadastro funcionou, mas o login é bloqueado | O e-mail ainda não foi confirmado; use "Reenviar e-mail de confirmação". |
| Erro de CORS no navegador | Inclua a URL do front em `SIMUL_CORS_ALLOWED_ORIGINS`. |
| Front mostra erro de API em produção | Confira `VITE_API_URL` e refaça o build do Static Site. |
| Web Push não ativa | O navegador precisa permitir notificações e o site precisa estar em HTTPS (ou `localhost`). |
| Lembretes não saem | Procure no log "O envio automático de lembretes está DESLIGADO" (falta `NOTIFICACAO_SCHEDULER_ENABLED=true`). Confira também a preferência com um canal ligado, se a rota tem cronograma ativo e se o servidor não ficou dormindo por mais de 15 minutos (o ping evita isso). |
