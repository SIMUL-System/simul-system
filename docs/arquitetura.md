# SIMUL — Arquitetura e funcionamento

Como o sistema é organizado, como cada fluxo se comporta, como os lembretes funcionam por dentro, a segurança, o front-end e os padrões de código.

> Parte da documentação do SIMUL. Visão geral e como rodar: [README](../README.md).

---

## 1. Arquitetura

### 1.1 Visão geral

```text
 Navegador (React + Vite)
        │  HTTPS / JSON  (JWT no cabeçalho Authorization)
        ▼
 API Spring Boot  ──────────────►  PostgreSQL (Flyway)
        │
        ├── Agendador (a cada minuto) ──► lembretes
        │        ├── EmailGateway ──► servidor SMTP
        │        └── Web Push ─────► serviço de push do navegador (VAPID)
        │
        └── Front-end consulta direto o Nominatim (OpenStreetMap) para localizar bairros
```

### 1.2 Monólito modular

O back-end é **um único serviço** organizado por **domínio de negócio**. Para o tamanho do projeto, isso dá o melhor equilíbrio: um deploy só, uma transação só, e ainda assim cada assunto fica isolado na sua pasta.

```text
business/
  cidade/        cidades atendidas e indicadores do painel por cidade
  usuario/       cadastro, login, confirmação de e-mail, recuperação de senha
  rota/          rotas (sempre de uma cidade), áreas atendidas (bairros) e consulta pública
  cronograma/    coletas por rota, dia e turno (horário opcional)
  notificacao/   preferências, histórico, agendador, e-mail e Web Push
  privacidade/   LGPD: aceite dos termos, cópia dos dados e exclusão da conta
  institucional/ página "Quem somos" (textos, fotos e equipe)
core/
  config/        CORS, relógio, Web Push (opcional), links para o front
  exception/     exceções de negócio e o GlobalExceptionHandler
  migracao/      V6 em Java (conta administrativa com e-mail cifrado)
  security/      JWT, BCrypt, criptografia do e-mail, limite de tentativas, tokens dos links
  status/        GET /api/status (verificação de saúde)
  util/          utilidades de texto
```

### 1.3 Camadas

Cada domínio segue a mesma divisão:

```text
Controller  →  Service (interface + Impl)  →  Validation / Mapper  →  Repository  →  Model
```

| Camada | Responsabilidade |
|---|---|
| `controller` | Recebe a requisição HTTP, aplica `@Valid` e a regra de acesso. **Nunca acessa o repositório.** |
| `dto` | `record`s de entrada e saída, separados. Nunca expõem senha nem hash. |
| `service` | Regras de negócio. A interface documenta o contrato; a `Impl` implementa. |
| `validation` | Regras reutilizáveis ("já existe?", "pertence ao usuário?") que lançam exceções de negócio. |
| `mapper` | Conversão entre entidade e DTO. |
| `repository` | Spring Data JPA. |
| `model` | Entidades JPA e enums. |

Toda exceção de negócio vive em `core/exception` e é convertida pelo `GlobalExceptionHandler` em um **ProblemDetail** (RFC 9457) com o status certo (400, 401, 403, 404, 409, 429 ou 503). Uma regra de negócio nunca vira erro 500; até um conflito de dados que escape da validação (dois pedidos iguais ao mesmo tempo) vira 409.

### 1.4 Padrão Strategy nas notificações

Cada canal é uma `NotificacaoStrategy` (`EmailNotificacaoStrategy`, `WebPushNotificacaoStrategy`). O `EnvioNotificacaoService` recebe todas as estratégias e escolhe pela enum `CanalNotificacao`. Para criar um canal novo basta outra classe `@Component` que implemente a interface; o fluxo principal não muda.

O **Web Push é opcional**: a estratégia e o cliente VAPID só existem quando as três variáveis `WEB_PUSH_VAPID_*` estão preenchidas (`WebPushConfigurado`). Sem elas, a aplicação sobe normalmente, `EnvioNotificacaoService.canalDisponivel(WEB_PUSH)` responde `false`, o ciclo ignora esse canal e a tela "Meus lembretes" mostra a notificação do navegador como desligada no servidor. O e-mail continua funcionando.

O transporte do e-mail fica atrás da interface `EmailGateway`, implementada pelo `SmtpEmailGateway` (Spring Mail). Quem envia não depende do SMTP diretamente, e os testes de sistema trocam o gateway por um dublê para ler os links e os lembretes sem enviar nada.

---

## 2. Como o sistema se comporta

### 2.1 Consulta pública

1. A página inicial pede `GET /api/rotas/areas`, que devolve **só cidade e bairro de rotas ativas**.
2. O morador escolhe a cidade e o bairro (com busca que ignora acentos).
3. O front pede `GET /api/rotas/consulta?cidade=…&bairro=…` e recebe a rota, as **coletas ativas** (dia + turno, com horário só quando a prefeitura informa), o **tipo de coleta** e o contorno do bairro (se houver).
4. A tela mostra os dias da semana com coleta, o horário ou o turno e a **próxima coleta**, calculada no navegador. Quando a fonte informa só o turno, a tela mostra o turno com a **faixa média da cidade** ("Turno noturno · aprox. 19:00 – 04:00", informada pela operadora) e avisa que o horário exato varia por rua; a orientação é deixar o lixo na calçada até 1 hora antes do início do turno. O título diz o tipo: "Coleta seletiva em …" (Goiânia) ou "Coleta convencional em …" (Aparecida de Goiânia, Trindade e Senador Canedo, que só têm a coleta de lixo comum cadastrada).
5. O mapa enquadra o **contorno salvo no SIMUL**. Se o bairro ainda não tem contorno, usa o que o **Nominatim** (OpenStreetMap) encontrar. Se nada for encontrado, avisa que não conseguiu localizar a região.
6. O morador pode mostrar a própria localização no mapa (geolocalização do navegador, só com permissão dele).

Bairro de **rota inativa** não aparece na lista e a consulta direta responde 404.

### 2.2 Cadastro e confirmação de e-mail

1. `POST /api/usuarios` cria a conta com perfil **USUARIO**, e-mail em minúsculas e senha em BCrypt (8 a 72 caracteres, o limite do BCrypt).
2. O sistema gera um **token aleatório de 256 bits**, guarda **apenas o hash SHA-256** e envia o link `…/verificar-email?token=…` (válido por 24 horas, configurável).
3. Ao abrir o link, `POST /api/usuarios/verificar-email` confirma o e-mail e invalida o token (uso único).
4. **Só é possível entrar depois de confirmar o e-mail.** Na tela de login, quem ainda não confirmou vê a opção "Reenviar e-mail de confirmação".
5. Se o envio do e-mail falhar no cadastro, a **conta continua criada**: a pessoa reenvia a confirmação pelo login.

### 2.3 Login e sessão

- `POST /api/auth/login` devolve um **JWT** válido por **1 hora** (configurável). O front guarda o token na `sessionStorage`, então ele some ao fechar a aba.
- E-mail ou senha errados → 401. E-mail não confirmado → 403 ("E-mail não verificado").
- **Limite de tentativas:** depois de **5 senhas erradas em 15 minutos** para o mesmo e-mail, o login dessa conta responde **429** até a janela passar. Um login certo zera a contagem. A contagem fica na memória do servidor e usa o índice HMAC do e-mail, não o e-mail.
- Quando o token vence, a primeira chamada recebe 401: o front **encerra a sessão e leva ao login** com o aviso "Sessão encerrada".

### 2.4 Recuperação de senha

1. `POST /api/usuarios/recuperar-senha` responde **sempre a mesma mensagem neutra**, exista ou não a conta, para não revelar quem é cadastrado.
2. Se a conta existe e está ativa, um link `…/redefinir-senha?token=…` é enviado (válido por 60 minutos e de uso único; só o mais recente vale).
3. `POST /api/usuarios/redefinir-senha` troca a senha (com confirmação) e invalida o token.
4. No máximo **3 pedidos por hora** para o mesmo e-mail (o mesmo vale para "reenviar confirmação"). Acima disso nada é enviado, e a resposta continua neutra. Uma falha do provedor de e-mail também fica só no log: um erro apenas para contas existentes revelaria quem é cadastrado.

### 2.5 Preferências de lembrete

- Cada usuário tem **uma** preferência: o **bairro** (a rota e os horários vêm dele), e-mail ligado/desligado, navegador ligado/desligado e antecedência de **0 a 72 horas**.
- Ligar o canal "navegador" pede permissão de notificação, registra o `sw.js` e inscreve o navegador (`POST /api/notificacoes/push/subscriptions`). Um navegador só pode estar ligado a **uma conta**, e só são aceitos endereços dos serviços de push dos navegadores (Google, Mozilla, Microsoft e Apple).
- Se o servidor estiver sem as chaves VAPID, o canal "navegador" aparece desligado com o aviso "As notificações do navegador estão desligadas no servidor"; o e-mail continua.

### 2.6 Guia de descarte

Página pública e lúdica, com conteúdo todo em `frontend/src/utils/guiaConteudo.js` (a equipe pode revisar o texto sem mexer nos componentes):

- **"Para onde vai?"**: 8 itens sorteados entre 16. A pessoa toca na lixeira certa (cores da Resolução CONAMA 275/2001), recebe a explicação e, no fim, um nível e o impacto ("7 itens foram para o lugar certo em vez do aterro").
- **4 passos** para separar.
- **Cartões dos materiais**, com o que vai e o que não vai em cada lixeira.
- **Mito ou verdade**: 5 afirmações com explicação.
- **Missão da semana**: hábitos para marcar, salvos no próprio navegador e reiniciados toda segunda-feira.

### 2.7 Painel administrativo

O painel é organizado **por cidade**. O menu tem Visão geral, Rotas, Áreas atendidas e Agenda da semana; a edição do "Quem somos" fica fora do menu e é aberta pelo botão **Editar esta página**, que só o administrador logado vê em `/quem-somos`. No topo de Visão geral, Rotas, Áreas atendidas e Agenda da semana fica o **seletor de cidade**, com o resumo dela (bairros, rotas ativas e coletas na semana). A cidade escolhida fica salva no navegador (`localStorage`, chave `simul.admin.cidade`) e vale para todas as seções; ao trocar, a seção recarrega só com os dados da nova cidade.

- **Visão geral:** indicadores da cidade, **Faixa dos turnos** (início e fim médios do turno diurno e do noturno na cidade, com a fonte; editável em `PUT /api/admin/cidades/{id}/turnos`), "Precisa de atenção" (áreas sem contorno, rotas ativas sem dia de coleta, rotas ativas sem bairros, bairros em rotas inativas), "O que a prefeitura não informa" (coletas só com turno e rotas sem tipo de coleta na fonte), a fonte dos dados da cidade e a tabela **Cidades atendidas**, que compara as cidades e permite trocar de cidade.
- **Rotas:** só as rotas da cidade. Cada rota é um padrão de coleta (**dias + turno**, horário opcional) e pertence a **uma única cidade**, definida na criação e que não muda depois. Só bairros da mesma cidade entram na rota; o back-end recusa com 409 qualquer tentativa de misturar cidades. A semana é editada **por turno** (bloco Diurno e bloco Noturno; um mesmo dia pode ter os dois) e salva de uma vez por `PUT /api/admin/cronogramas/rota/{rotaId}`. O horário só é preenchido quando a prefeitura informa ("A prefeitura informa o horário deste turno"). O tipo de coleta (seletiva, convencional ou não informado) e a fonte aparecem na rota. Desativar uma rota pede confirmação; **nada é apagado**. A preferência do morador guarda o **bairro**: ao mover um bairro, os lembretes passam a seguir a nova rota sem ação do morador.
- **Áreas atendidas:** só os bairros da cidade. A cidade do bairro é a da rota (campo fixo no formulário); bairro é único por cidade. O contorno é desenhado no mapa (Polygon/MultiPolygon GeoJSON) ou buscado no OpenStreetMap ("Buscar contornos no mapa").
- **Agenda da semana:** coletas da cidade por dia, com o turno (e o horário, se houver). "Mudar horário de várias rotas" escolhe o **turno** e as rotas e aplica o novo horário — ou volta a mostrar só o turno — em todas de uma vez (`PUT /api/admin/cronogramas/lote/horario`, tudo ou nada). Só pode haver **uma coleta ativa por rota, dia e turno**.

### 2.8 Quando o servidor está "acordando"

Na hospedagem gratuita o back-end dorme depois de 15 minutos sem uso e a primeira resposta pode levar perto de 1 minuto. Quando uma requisição passa de 6 segundos, o site mostra "Conectando ao servidor…". O limite de espera é de 75 segundos; depois disso aparece uma mensagem clara para tentar de novo.

---

## 3. Lembretes: como funcionam por dentro

### 3.1 O ciclo

O `NotificacaoScheduler` roda **a cada minuto** (cron `0 * * * * *`, fuso `America/Sao_Paulo`) quando `NOTIFICACAO_SCHEDULER_ENABLED=true`. Cada ciclo tem duas etapas independentes; um erro numa não impede a outra:

1. **Lembretes do minuto** (`ProcessamentoNotificacaoLoteService`)
2. **Novas tentativas** das falhas (`ProcessamentoRetryNotificacaoService`)

Com o agendador desligado, o log mostra um aviso na inicialização ("O envio automático de lembretes está DESLIGADO").

### 3.2 Quando um lembrete "vence"

Para cada preferência elegível (usuário ativo, bairro numa rota ativa e pelo menos um canal ligado):

```text
fim da janela    = minuto atual (sem segundos) + antecedência
início da janela = fim da janela − 15 minutos (NOTIFICACAO_JANELA_RECUPERACAO_MINUTOS)
```

O lembrete vence se a rota tem um **cronograma ativo** cujo início cai em **(início da janela, fim da janela]**. Quando a prefeitura informa só o turno, o início é o **começo do turno na cidade** (faixa da operadora, por exemplo 19:00 no noturno de Goiânia). Sem faixa cadastrada, usa a referência do turno: diurno 06:00, noturno 18:00 (`Turno.inicioReferencia`).

**Por que uma janela:** o agendador usa uma única thread. Se um ciclo passar de um minuto (envio lento), se a aplicação reiniciar ou houver deploy, alguns minutos não são processados. Com a janela, o ciclo seguinte ainda encontra a coleta e envia o lembrete com poucos minutos de atraso, em vez de perdê-lo. A deduplicação (3.3) impede que a mesma coleta gere dois lembretes.

> Exemplo: coleta na quarta às 07:00 e antecedência de 48 h → o lembrete sai na **segunda às 07:00**.
> Calcular a partir da coleta alvo (e não da "próxima coleta a partir de agora") evita perder o lembrete quando a antecedência é maior que o intervalo entre duas coletas.

### 3.3 Sem lembrete duplicado

Antes de enviar, o sistema **reserva** o envio em `historico_notificacoes`. Uma restrição única em `(usuario, rota, data_hora_coleta, canal)` garante que, mesmo com o ciclo rodando duas vezes, cada lembrete sai **uma vez por canal**.

### 3.4 Situações e novas tentativas

| Situação | Significado |
|---|---|
| `PENDENTE` | reservado, sendo enviado. Se ficar assim por mais de **10 minutos** (o processo caiu antes de enviar), volta para a fila de novas tentativas |
| `ENVIADO` | entregue ao provedor |
| `FALHA` | não foi entregue; nova tentativa em **5 minutos**, até **3 tentativas** |
| `CANCELADO` | não será reenviado: o usuário desligou o canal, trocou de rota, ou a rota/conta foi desativada |

A nova tentativa usa o **mesmo canal** da falha (e-mail ou Web Push) e confere a configuração **atual** do usuário antes de reenviar. Se o canal deixou de existir no servidor (Web Push sem chaves VAPID), o reenvio é cancelado. Inscrições de navegador que o serviço de push responde como expiradas (HTTP 404/410) são apagadas.

### 3.5 Texto

> Assunto: **SIMUL - Lembrete de coleta**
> Com horário: "Olá, Ana! A coleta seletiva da rota Goiânia - Diurna (seg) está prevista para 30/11/2026 às 07:00."
> Só com turno: "Olá, Ana! A coleta convencional da rota Trindade - Noturna (seg) está prevista para 30/11/2026, no turno noturno (aprox. das 18:00 às 03:00; o horário exato varia por rua)."

O texto diz "coleta seletiva" ou "coleta convencional" conforme o tipo da rota (`SELETIVA`, `CONVENCIONAL`; `NAO_INFORMADO` vira só "coleta").

No Web Push, o assunto vira o título da notificação e o texto vira o corpo.

---

## 4. Segurança

| Proteção | Como |
|---|---|
| Senhas | BCrypt (custo 10), até 72 **bytes** (acentos ocupam 2; acima disso a API responde 400, nunca 500). Nunca devolvidas pela API. |
| Força bruta | 5 senhas erradas em 15 minutos bloqueiam o login daquela conta (429). Recuperação de senha e reenvio da confirmação: até 3 por hora por e-mail. |
| E-mail no banco | Criptografado com **AES-256-GCM** (IV aleatório a cada gravação). Login e unicidade usam o índice `email_hash` (**HMAC-SHA256**), sem decifrar a tabela. As duas chaves são derivadas de `SIMUL_DADOS_CHAVE`; sem ela, quem copiar o banco não lê os e-mails. A conversão é transparente (`EmailCriptografadoConverter`). |
| Fotos enviadas | Tipo conferido pelos primeiros bytes do arquivo (só JPEG, PNG e WebP; SVG recusado), até 3 MB. O front reduz para 1600 px e descarta metadados da câmera. |
| Autenticação | JWT HS256 sem sessão no servidor. `JWT_SECRET` em Base64 com no mínimo 256 bits; a aplicação não sobe sem ele. |
| Perfis | `USUARIO` e `ADMIN`, no claim `roles`. Endpoints de admin exigem `hasRole('ADMIN')`. O cadastro público sempre cria `USUARIO`. |
| Links por e-mail | Token aleatório de 256 bits, guardado só como hash SHA-256, com validade e uso único. |
| Web Push | O endereço da inscrição só é aceito se for `https` de um serviço de push dos navegadores (Google, Mozilla, Microsoft, Apple). Sem isso, alguém poderia fazer o servidor chamar endereços internos (SSRF). |
| Contas | Resposta neutra em "esqueci minha senha" e "reenviar confirmação", inclusive quando o provedor de e-mail falha. Conta inativa não entra. O cadastro responde 409 para e-mail já usado (decisão de usabilidade: a pessoa precisa saber que já tem conta). |
| Erros | 401/403 em ProblemDetail. Exceções de negócio com status próprio; causas técnicas (como falha de SMTP) ficam só no log. |
| CORS | Só as origens de `SIMUL_CORS_ALLOWED_ORIGINS`, apenas em `/api/**`. |
| Segredos | Sempre em variáveis de ambiente; nenhum segredo no repositório. |
| LGPD | Aceite dos termos registrado (data e versão), cópia dos dados em JSON, exclusão da conta com senha, aviso de armazenamento essencial (sem cookies de rastreamento). Ver 4.1. |
| Banco | Restrições no próprio PostgreSQL (ver [banco.md](banco.md#3-regras-garantidas-pelo-banco)). |
| Limitações conhecidas | O JWT vale até expirar (1 h): trocar a senha ou rebaixar um admin não derruba o token já emitido. O `sub` do token é o e-mail. |

### 4.1 LGPD e privacidade

| Direito ou obrigação | Onde está |
|---|---|
| Transparência | `/privacidade` (Política de Privacidade e cookies) e `/termos` (Termos de Uso), em linguagem simples, com link no rodapé |
| Registro do consentimento | Cadastro exige aceite; `usuarios.termos_aceitos_em` e `termos_versao`. Ao mudar `VERSAO_TERMOS` em `frontend/src/conteudo/legal.js`, quem já tem conta recebe o pedido de novo aceite ao entrar |
| Acesso e portabilidade | Minha conta → "Baixar meus dados" (`GET /api/usuarios/me/dados`, JSON) |
| Eliminação | Minha conta → "Excluir minha conta" (`DELETE /api/usuarios/me`, pede a senha): apaga histórico, preferência, navegadores, links e a conta. A conta ADMIN não pode ser excluída por aqui |
| Revogação do consentimento | Desligar as notificações em Meus lembretes |
| Cookies | Só armazenamento essencial (sessão, tema, progresso do guia); aviso único na primeira visita |
| Segurança | E-mail criptografado, senha com BCrypt, HTTPS, sessão de 1 hora |

### 4.2 Observabilidade

| Sinal | Onde | Acesso |
|---|---|---|
| Saúde | `GET /actuator/health` (inclui o PostgreSQL); sondas `/actuator/health/liveness` e `/readiness` | Público: só `UP`/`DOWN`. Detalhes (banco, disco) só para ADMIN |
| Informações | `GET /actuator/info` (nome, descrição, versão do Java) | Público |
| Métricas | `GET /actuator/metrics` (JVM, HTTP, pool de conexões) e as do SIMUL: `simul.lembretes{situacao}` (contagem do histórico por situação) e `simul.lembretes.ciclo` (tempo de cada ciclo do agendador) | Somente ADMIN (JWT) |
| Logs | Cada linha leva o ID da requisição (`[X-Request-Id]`), que também volta no cabeçalho da resposta; os ciclos do agendador usam `ciclo-AAAAMMDD-HHMM` | Logs da Render / console |

- O `CorrelacaoRequisicaoFilter` roda antes do Spring Security, reaproveita um `X-Request-Id` válido vindo do proxy (Nginx no docker-compose) e troca valores inválidos, para ninguém injetar texto no log.
- O SMTP fica fora do health (`management.health.mail.enabled=false`): na Render as portas SMTP são bloqueadas e um provedor de e-mail fora do ar não deve tirar a API do ar.
- As métricas dos lembretes são lidas do banco, então continuam certas depois de um reinício.

---

## 5. Front-end

### 5.1 Rotas

| Caminho | Acesso | Página |
|---|---|---|
| `/` | público | Consulta da coleta |
| `/quem-somos`, `/termos`, `/privacidade` | público | Quem somos, Termos de Uso e Política de Privacidade |
| `/guia-de-descarte` | público | Guia interativo |
| `/cadastro`, `/login` | público | Criar conta e entrar |
| `/verificar-email`, `/recuperar-senha`, `/redefinir-senha` | público | Links enviados por e-mail |
| `/minha-conta`, `/preferencias` | logado (`RotaProtegida`) | Conta e lembretes |
| `/admin`, `/admin/rotas`, `/admin/areas`, `/admin/cronogramas`, `/admin/quem-somos` | ADMIN (`RotaAdmin`) | Painel |

Todas as páginas são carregadas sob demanda (`React.lazy`), e o mapa só é baixado quando aparece.

### 5.2 Camada de serviços

As páginas **nunca** chamam `fetch` diretamente. Tudo passa por `src/services/*`, que usa `apiRequest` (`services/api.js`). Ele cuida de:

- JSON e cabeçalho `Authorization: Bearer …`;
- mensagens de erro legíveis (lê o `detail` do ProblemDetail);
- tempo-limite de 75 segundos e o aviso "Conectando ao servidor…" depois de 6 segundos;
- evento de **sessão expirada** quando uma chamada autenticada recebe 401.

### 5.3 Design system e acessibilidade

- **Identidade:** azul institucional `#0b5cad`, verde `#1a7a43` e amarelo de destaque `#f2b705`; fonte Public Sans; **tema claro e escuro** (salvo no navegador e aplicado antes do React, sem piscar).
- **Tokens** em `src/styles/tokens.css`; componentes reutilizáveis como `Alerta`, `CampoTexto`, `CampoSenha`, `Interruptor`, `DialogoConfirmacao` e `PainelLateral`.
- **Acessibilidade:** contraste mínimo de 4,5:1 no texto, foco visível, navegação por teclado, áreas de toque de 44 px, `aria-live` nas mensagens, link "Pular para o conteúdo", diálogos modais nativos (`<dialog>`) e respeito a "reduzir movimento".
- **Responsivo** a partir de 360 px de largura.

---

## 6. Padrões de código

- **Java:** 4 espaços, até 120 colunas, um Javadoc curto em cada classe e nos métodos públicos das interfaces, validações, mappers, repositórios e controllers. As classes `Impl` herdam a documentação da interface. Imports em grupos: pacote do SIMUL, bibliotecas, `java.*` e `import static`.
- **JavaScript/React:** 2 espaços, sem ponto e vírgula, aspas simples, até 100 colunas (`frontend/.prettierrc.json`). Formatar com `npx prettier --write src`.
- **Todos os editores:** `.editorconfig` na raiz.
- **Commits:** Conventional Commits (`feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`), por exemplo `fix(notificacao): reenvia Web Push pelo mesmo canal`.
- **Banco:** só por migration nova (`V7__descricao.sql`, `V8__…`), a partir da base consolidada V1–V6.
- **Comentários:** em português, explicando o **porquê** e a regra de negócio (não o que a linha já diz). Javadoc curto nas interfaces de service e nos métodos públicos de regra; JSDoc curto em hooks e utils.
