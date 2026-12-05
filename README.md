# SIMUL — Sistema Integrado de Monitoramento Urbano de Limpeza

Plataforma web para o morador consultar **dias, turnos e área da coleta** do seu bairro, receber **lembretes automáticos por e-mail** antes da coleta e aprender a **separar o lixo** com um guia interativo. A prefeitura (ou a equipe responsável) mantém cidades, rotas, bairros e horários por um **painel administrativo**.

> Projeto acadêmico do curso de Análise e Desenvolvimento de Sistemas — Faculdade SENAI FATESG, Goiânia, 2026.

---

## Sumário

1. [O problema e a proposta](#1-o-problema-e-a-proposta)
2. [O que o sistema faz](#2-o-que-o-sistema-faz)
3. [Escopo](#3-escopo)
4. [Tecnologias](#4-tecnologias)
5. [Estrutura do repositório](#5-estrutura-do-repositório)
6. [Como rodar](#6-como-rodar)
7. [Testes](#7-testes)
8. [Deploy](#8-deploy)
9. [Documentação detalhada](#9-documentação-detalhada)
10. [Fora do escopo e próximos passos](#10-fora-do-escopo-e-próximos-passos)
11. [Equipe](#11-equipe)

---

## 1. O problema e a proposta

Moradores nem sempre sabem em que dia e turno a coleta passa no seu bairro. Quando a informação está espalhada ou é difícil de achar, o lixo é colocado na rua no dia errado, o reciclável acaba no lixo comum ou fica acumulado em casa.

O SIMUL reúne essa informação num **site responsivo** (computador e celular) e vai além da consulta:

- **lembra** o morador antes da coleta, por e-mail (canal oficial) e, se ele quiser, por notificação do navegador;
- **ensina** a separar os materiais, com um guia em formato de jogo;
- **dá ao poder público** um painel simples, organizado por cidade, para manter rotas, bairros e horários.

A entrega é uma **plataforma web**. Não há aplicativo nativo.

---

## 2. O que o sistema faz

### Para qualquer pessoa (sem login)

| Funcionalidade | Onde |
|---|---|
| Consultar a coleta: escolher cidade e bairro e ver a rota, o tipo de coleta, os dias, o turno (com a faixa de horário aproximada) e a **próxima coleta** | Página inicial `/` |
| Ver o bairro no **mapa** (OpenStreetMap), com o contorno da área e a localização do próprio morador | Página inicial |
| Aprender a separar o lixo: jogo "Para onde vai?", cartões dos materiais, "mito ou verdade" e missão da semana | `/guia-de-descarte` |
| Criar conta (com aceite dos termos), confirmar o e-mail, entrar e recuperar a senha | `/cadastro`, `/login`, `/recuperar-senha` |
| Conhecer a equipe e o projeto; ler os Termos de Uso e a Política de Privacidade | `/quem-somos`, `/termos`, `/privacidade` |

### Para o morador logado

| Funcionalidade | Onde |
|---|---|
| Escolher o bairro do lembrete, os canais (e-mail e/ou navegador) e a antecedência (0 a 72 horas) | `/preferencias` |
| Ver os próprios dados, **baixar uma cópia** (LGPD) e **excluir a conta** | `/minha-conta` |

### Para o administrador (perfil ADMIN)

Todo o painel é **por cidade**: um seletor no topo escolhe a cidade e todas as seções mostram só os dados dela.

| Funcionalidade | Onde |
|---|---|
| Visão geral: indicadores, faixa média dos turnos da cidade, pendências e comparação entre cidades | `/admin` |
| Rotas: dias e turnos da semana (horário opcional), bairros da rota, tipo de coleta e fonte | `/admin/rotas` |
| Áreas atendidas: busca, filtros e desenho do contorno no mapa (ou busca no OpenStreetMap) | `/admin/areas` |
| Agenda da semana e alteração de horário de várias coletas de uma vez | `/admin/cronogramas` |
| Edição da página "Quem somos" (botão "Editar esta página") | `/admin/quem-somos` |

---

## 3. Escopo

**Dentro do escopo:** consulta pública por cidade e bairro; rota, dias e turnos; cadastro, confirmação de e-mail e login com JWT; preferências de lembrete; envio automático com deduplicação e novas tentativas; guia de descarte; mapa OpenStreetMap com a localização do morador; painel administrativo; direitos do titular (LGPD).

**Canais de lembrete:**

- o **e-mail é o canal oficial** e sempre está disponível;
- o **Web Push** (notificação do navegador) é **complementar e opcional**. Ele substitui, na web, a notificação que um aplicativo de celular daria. Depende de o morador permitir notificações e de o servidor ter as chaves VAPID configuradas. Sem as chaves, o sistema funciona normalmente só com o e-mail.

**Dados cadastrados:** quatro cidades da Região Metropolitana de Goiânia, com 947 bairros, 53 rotas e 161 coletas por semana. Goiânia tem a **coleta seletiva**. Aparecida de Goiânia, Trindade e Senador Canedo têm a **coleta convencional**, que é a programação divulgada por bairro nesses municípios. Detalhes em [docs/banco.md](docs/banco.md#4-dados-que-já-vêm-no-banco).

**Fora do escopo:** rastreamento do caminhão em tempo real, GPS de veículos, alerta por aproximação do caminhão e aplicativo mobile nativo. O mapa mostra a **área** atendida e a localização do **morador**; ele não acompanha caminhões.

---

## 4. Tecnologias

| Camada | Tecnologia |
|---|---|
| Back-end | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Mail, OAuth2 Resource Server), Maven Wrapper, Lombok |
| Banco | PostgreSQL, migrations com Flyway, Hibernate em modo `validate` |
| Autenticação | JWT HS256 (sem sessão no servidor), senhas com BCrypt, e-mail cifrado com AES-256-GCM |
| E-mail | SMTP (Spring Mail), configurado pelas variáveis `SMTP_*` |
| Web Push (opcional) | `nl.martijndwars:web-push` com chaves VAPID e Bouncy Castle |
| Front-end | React 19, Vite 8, React Router 7 |
| Mapas | Leaflet + React-Leaflet, tiles do OpenStreetMap, Geoman (desenho do contorno) e Nominatim (localizar bairros) |
| Infra | Docker (back-end e front-end), docker-compose (ambiente local completo), Render com Blueprint `render.yaml` (web service + static site + PostgreSQL), GitHub Actions (CI e backup diário do banco) |
| Observabilidade | Spring Boot Actuator (health com banco, sondas, métricas), métricas dos lembretes (Micrometer), ID de correlação nos logs |

---

## 5. Estrutura do repositório

```text
simul-system/
├── .github/workflows/ci.yml      CI: testes do back-end, lint, testes e build do front-end
├── .github/workflows/backup.yml  backup diário do banco da Render (cifrado e testado)
├── render.yaml                   Blueprint da Render: a infraestrutura como código
├── docker-compose.yml            banco + back-end + front-end + e-mail de teste com um comando
├── .env.example                  modelo dos segredos do docker-compose
├── .editorconfig                 indentação e fim de linha para todos os editores
├── README.md                     esta visão geral
├── docs/
│   ├── arquitetura.md            camadas, fluxos, lembretes por dentro, segurança, front-end, padrões
│   ├── api.md                    todos os endpoints
│   ├── banco.md                  migrations, regras do banco e dados carregados
│   ├── execucao-e-deploy.md      rodar localmente, testes, Render, variáveis, problemas comuns
│   ├── levantamento-dados-municipais.md   fontes das prefeituras e pendências
│   └── importacao/               scripts e fontes que geraram a V5 (ver LEIAME.md)
├── backend/
│   ├── Dockerfile                build em duas etapas, executa sem root, fuso de São Paulo
│   ├── pom.xml
│   ├── mvnw, mvnw.cmd, .mvn/     Maven Wrapper (não precisa instalar o Maven)
│   └── src/
│       ├── main/java/com/simulsystem/backend/
│       │   ├── business/{cidade,usuario,rota,cronograma,notificacao,privacidade,institucional}/
│       │   └── core/{config,exception,migracao,security,status,util}/
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/      V1 … V5 (SQL); a V6 é Java, em core/migracao
│       └── test/                  testes JUnit 5 + Mockito
└── frontend/
    ├── index.html                 aplica o tema salvo antes de o React carregar
    ├── public/sw.js               service worker que exibe as notificações Web Push
    └── src/
        ├── App.jsx                rotas e tratamento de sessão expirada
        ├── components/            componentes (admin, coleta, form, guia, auth…)
        ├── hooks/                 tema claro/escuro, cores do mapa e cidade do painel admin
        ├── pages/                 uma página por rota (admin em pages/admin)
        ├── services/              ÚNICO lugar que chama a API (via apiRequest)
        ├── styles/                tokens do design system e CSS por área
        └── utils/                 funções puras (coleta, cronogramas, áreas, texto, guia)
```

---

## 6. Como rodar

Pré-requisitos: Git, **JDK 21**, **Node 22** e **PostgreSQL**. O passo a passo completo, com geração das chaves e todas as variáveis, está em [docs/execucao-e-deploy.md](docs/execucao-e-deploy.md#1-executando-localmente).

1. Crie o banco: `CREATE DATABASE simul;` (o Flyway cria as tabelas e carrega os dados na primeira execução).
2. Gere dois valores diferentes com `openssl rand -base64 32`: um para `JWT_SECRET` e outro para `SIMUL_DADOS_CHAVE`. **Guarde a `SIMUL_DADOS_CHAVE`**: sem ela os e-mails gravados não podem mais ser lidos.
3. Defina as variáveis do back-end: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `SIMUL_DADOS_CHAVE`, `SMTP_*` e `NOTIFICACAO_SCHEDULER_ENABLED=true`. As chaves `WEB_PUSH_VAPID_*` são opcionais.
4. Suba o back-end: `cd backend && ./mvnw spring-boot:run` (Windows: `.\mvnw.cmd spring-boot:run`).
5. Suba o front-end: `cd frontend && npm ci && npm run dev`. Abra `http://localhost:5173`.

---

## 7. Testes

```bash
cd backend && ./mvnw clean test        # esperado: BUILD SUCCESS, 0 falhas
cd frontend && npm test && npm run lint && npm run build
```

São testes unitários (JUnit 5 + Mockito no back-end; `node:test` no front-end), de integração com o PostgreSQL real (tag `integracao`) e de sistema que percorrem a jornada completa do morador e do administrador (tag `sistema`). Eles cobrem o cálculo e o envio dos lembretes, os cronogramas, as rotas, os usuários, a segurança, a LGPD, a observabilidade e a carga das cidades. O GitHub Actions roda tudo em cada push para a `main`, com um PostgreSQL temporário, e a Render só publica quando o CI passa. Detalhes em [docs/execucao-e-deploy.md](docs/execucao-e-deploy.md#2-testes-e-integração-contínua).

---

## 8. Deploy

Back-end como **Web Service Docker** e front-end como **Static Site** na Render. O e-mail sai por **SMTP**; no plano gratuito da Render as portas SMTP são bloqueadas, então lá o envio de e-mail só funciona num plano pago (localmente e no docker-compose funciona normalmente). Antes da apresentação, confira:

- `NOTIFICACAO_SCHEDULER_ENABLED=true` (sem ela nenhum lembrete é enviado; o log avisa);
- `SIMUL_DADOS_CHAVE` cadastrada e guardada em local seguro;
- a **senha da conta administrativa trocada** pelo "Esqueci minha senha" (o hash inicial está no código da migration V6);
- o ping externo a cada 10 minutos em `/api/status`, que mantém a instância gratuita acordada.

Passo a passo e checklist completo em [docs/execucao-e-deploy.md](docs/execucao-e-deploy.md#3-deploy-na-render).

---

## 9. Documentação detalhada

| Documento | Conteúdo |
|---|---|
| [docs/arquitetura.md](docs/arquitetura.md) | Monólito modular e camadas, como cada fluxo se comporta, lembretes por dentro (janela de recuperação, deduplicação, novas tentativas), segurança e LGPD, front-end e padrões de código |
| [docs/api.md](docs/api.md) | Todos os endpoints, com método, caminho e perfil de acesso |
| [docs/banco.md](docs/banco.md) | Migrations V1–V6, regras garantidas pelo PostgreSQL, os dados das quatro cidades e o backup |
| [docs/execucao-e-deploy.md](docs/execucao-e-deploy.md) | Rodar localmente (inclusive com docker-compose), testes e CI, Render e Blueprint, variáveis de ambiente e problemas comuns |
| [docs/levantamento-dados-municipais.md](docs/levantamento-dados-municipais.md) | Fontes das prefeituras, padrões, inconsistências e pendências |
| [docs/importacao/LEIAME.md](docs/importacao/LEIAME.md) | Como a V5 foi gerada e como conferir ou refazer a importação |

---

## 10. Fora do escopo e próximos passos

Não fazem parte desta entrega: rastreamento do caminhão em tempo real, GPS de veículos, alerta por aproximação e aplicativo nativo. A arquitetura permite evoluir nessa direção depois, sem confundir essas funções com a geolocalização atual, que é a do **morador**.

Melhorias possíveis:

- confirmar com as operadoras o horário de cada rota (hoje a maioria mostra a faixa média do turno);
- cadastrar a coleta seletiva de Aparecida de Goiânia, Trindade e Senador Canedo;
- tela de histórico de envios no painel admin;
- importação de horários por planilha;
- domínio próprio de e-mail (melhor entrega que o remetente Gmail);
- invalidar o JWT ao trocar a senha (hoje ele vale até expirar, em 1 hora).

---

## 11. Equipe

- Caio Vinicius Souza Martins
- Davi Martins Alexandre
- Enzo Aquino Guimarães
- Fernando Papacosta Porta Pereira
- Renato Borges Campos

**SIMUL — Sistema Integrado de Monitoramento Urbano de Limpeza**
