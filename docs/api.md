# SIMUL — API

Endpoints do back-end, com método, caminho, perfil de acesso e o que fazem.

> Parte da documentação do SIMUL. Visão geral e como rodar: [README](../README.md).

---

Base local: `http://localhost:8080`. Erros seguem o formato ProblemDetail (400 dados inválidos, 401 sem login, 403 sem permissão, 404 não encontrado, 409 conflito, 429 muitas tentativas, 503 e-mail indisponível):

```json
{ "type": "about:blank", "title": "Dados inválidos", "status": 400,
  "detail": "A senha deve possuir entre 8 e 72 caracteres.",
  "erros": { "senha": "A senha deve possuir entre 8 e 72 caracteres." } }
```

## 1. Públicos

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/status` | Verificação de saúde: `{"status":"ok"}` (usado pelo ping externo) |
| GET | `/actuator/health` | Saúde com o banco: `{"status":"UP"}`; sondas em `/actuator/health/liveness` e `/readiness`. Detalhes só para ADMIN |
| GET | `/actuator/info` | Nome e descrição da aplicação e versão do Java |
| GET | `/api/rotas/areas` | Cidades e bairros de rotas ativas |
| GET | `/api/rotas/consulta?cidade=&bairro=` | Rota, contorno e horários ativos do bairro |
| POST | `/api/usuarios` | Cadastro |
| POST | `/api/usuarios/verificar-email` | Confirma o e-mail pelo token |
| POST | `/api/usuarios/reenviar-verificacao` | Reenvia o link (resposta neutra) |
| POST | `/api/usuarios/recuperar-senha` | Envia o link de redefinição (resposta neutra) |
| POST | `/api/usuarios/redefinir-senha` | Troca a senha pelo token |
| POST | `/api/auth/login` | Devolve o JWT (429 depois de 5 senhas erradas em 15 min) |
| GET | `/api/notificacoes/push/public-key` | `{ "disponivel": true, "publicKey": "…" }`; sem chaves VAPID no servidor, `disponivel: false` |
| GET | `/api/institucional` | Textos, fotos da faculdade e equipe do "Quem somos" |
| GET | `/api/institucional/imagens/{id}` | Arquivo da imagem (cache de 30 dias) |

## 2. Usuário logado

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/usuarios/me` | Dados do usuário logado |
| GET | `/api/usuarios/me/dados` | Cópia dos dados pessoais (LGPD) |
| DELETE | `/api/usuarios/me` | Excluir a conta (corpo: `{ "senha": "..." }`) |
| PUT | `/api/usuarios/me/termos` | Aceitar a versão atual dos termos (corpo: `{ "versao": "2026-11" }`) |
| GET / POST / PUT | `/api/notificacoes/preferencias` | Ler, criar e alterar a preferência de lembrete |
| GET / POST | `/api/notificacoes/push/subscriptions` | Listar e inscrever navegadores (endpoint só de serviços de push conhecidos) |
| DELETE | `/api/notificacoes/push/subscriptions?endpoint=` | Cancelar a inscrição do navegador |

## 3. Administrador

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/admin/cidades` | Cidades com indicadores (rotas, bairros, coletas, pendências) |
| GET | `/api/admin/cidades/{id}` | Uma cidade com indicadores |
| PUT | `/api/admin/cidades/{id}/turnos` | Faixa média do turno diurno e do noturno na cidade (e a fonte) |
| GET / POST | `/api/admin/rotas` | Listar (`?cidadeId=` filtra) e criar rotas (`cidadeId` obrigatório, `tipoColeta` opcional) |
| PUT | `/api/admin/rotas/{id}` | Editar nome, descrição e tipo (a cidade não muda: 409) |
| PATCH | `/api/admin/rotas/{id}/status?ativo=` | Ativar/desativar |
| GET / POST | `/api/admin/rotas/areas` | Listar (`?cidadeId=` filtra) e criar áreas (a cidade é a da rota) |
| PUT | `/api/admin/rotas/areas/{id}` | Editar bairro e rota (rota de outra cidade: 409) |
| PUT | `/api/admin/rotas/areas/{id}/geometria` | Salvar o contorno GeoJSON |
| PUT | `/api/admin/rotas/{id}/bairros` | Cadastrar bairros novos na rota e mover para ela os de outra rota da mesma cidade |
| GET / POST | `/api/admin/cronogramas` | Listar (`?cidadeId=` filtra) e criar coletas (dia + `turno`, horário opcional) |
| PUT | `/api/admin/cronogramas/{id}` | Editar um horário |
| PATCH | `/api/admin/cronogramas/{id}/status?ativo=` | Ativar/desativar |
| PUT | `/api/admin/cronogramas/lote/horario` | Mudar início e fim de várias coletas, ou limpar o horário (tudo ou nada) |
| PUT | `/api/admin/cronogramas/rota/{rotaId}` | Definir dias e turnos da semana da rota (tudo ou nada) |
| GET | `/api/admin/usuarios/verificar-acesso` | 204 para ADMIN (usado nos testes de segurança) |
| GET | `/actuator/metrics` e `/actuator/metrics/{nome}` | Métricas (JVM, HTTP, banco) e as dos lembretes: `simul.lembretes` (por situação) e `simul.lembretes.ciclo` |
| PUT | `/api/admin/institucional` | Textos do "Quem somos" |
| POST | `/api/admin/institucional/fotos` | Nova foto da faculdade (multipart: `arquivo`, `legenda`) |
| PUT / DELETE | `/api/admin/institucional/fotos/{id}` | Trocar a legenda / remover |
| PUT | `/api/admin/institucional/fotos/ordem` | Nova ordem da galeria (`{ "ids": [...] }`) |
| POST | `/api/admin/institucional/integrantes` | Novo integrante |
| PUT / DELETE | `/api/admin/institucional/integrantes/{id}` | Editar / remover |
| PUT / DELETE | `/api/admin/institucional/integrantes/{id}/foto` | Trocar (multipart `arquivo`) / tirar a foto |
| PUT | `/api/admin/institucional/integrantes/ordem` | Nova ordem da equipe |

Exemplo do lote:

```json
PUT /api/admin/cronogramas/lote/horario
{ "ids": [1, 2, 3], "horarioInicio": "19:00", "horarioFim": "23:59" }
```
