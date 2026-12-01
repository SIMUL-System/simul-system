# SIMUL — Banco de dados

Regras do Flyway, migrations, restrições garantidas pelo PostgreSQL, os dados que já vêm carregados e o backup.

> Parte da documentação do SIMUL. Visão geral e como rodar: [README](../README.md).

---

## 1. Regras gerais

- `spring.jpa.hibernate.ddl-auto=validate`: o Hibernate **só confere** o schema; quem cria e altera é o **Flyway**.
- Toda mudança estrutural é uma **migration nova**. **Nunca edite uma migration já aplicada**: o Flyway confere o checksum e a aplicação deixa de subir (ver [execucao-e-deploy.md](execucao-e-deploy.md#5-problemas-comuns)).

## 2. Migrations

As migrations foram **consolidadas** em 26/11/2026: o histórico de 26 versões (com tabelas criadas e alteradas várias vezes, cargas antigas de Senador Canedo e um admin de teste) virou um esquema limpo, igual ao final. Bancos criados antes disso precisam ser recriados uma vez (ver [execucao-e-deploy.md](execucao-e-deploy.md#5-problemas-comuns)).

| Versão | Conteúdo |
|---|---|
| V1 | `usuarios` (e-mail cifrado + `email_hash`, aceite dos termos), `tokens_verificacao_email`, `tokens_recuperacao_senha` |
| V2 | `cidades` (com a faixa média dos turnos), `rotas`, `areas_atendidas`, `cronogramas` |
| V3 | `preferencias_notificacao` (ligada ao bairro), `historico_notificacoes`, `push_subscriptions` |
| V4 | "Quem somos": `imagens` (BYTEA), `conteudo_institucional`, `fotos_instituicao`, `integrantes` |
| V5 | dados das quatro cidades: cidades, rotas, coletas e 947 bairros (gerada por `docs/importacao/gerar_dados_cidades.py`) |
| V6 | **migration em Java** (`core/migracao/V6__ContaAdministrativa`): cria a conta administrativa com o e-mail cifrado pela `SIMUL_DADOS_CHAVE` |

## 3. Regras garantidas pelo banco

| Regra | Como |
|---|---|
| E-mail único | índice único em `email_hash` |
| Um bairro por cidade | índice único em `(cidade_id, UPPER(bairro))` |
| Rota numa única cidade | `rotas.cidade_id NOT NULL` |
| Bairro só em rota da própria cidade | FK composta `areas_atendidas (rota_id, cidade_id) → rotas (id, cidade_id)` |
| Uma coleta **ativa** por rota, dia e turno | índice único parcial `(rota_id, dia_semana, turno) WHERE ativo` |
| Horário completo ou nenhum | `CHECK ((horario_inicio IS NULL) = (horario_fim IS NULL))` |
| Turno e tipo de coleta válidos | `CHECK` |
| Antecedência de 0 a 72 horas | `CHECK` |
| Canal e situação da notificação válidos | `CHECK` |
| Início do cronograma diferente do fim | `CHECK` (fim menor que o início é permitido: coleta que passa da meia-noite) |

## 4. Dados que já vêm no banco

As cidades, bairros, rotas e coletas vêm das fontes municipais de `Cidade.Bairros.Horarios.zip` (V5). O levantamento completo, com padrões, inconsistências e pendências, está em [levantamento-dados-municipais.md](levantamento-dados-municipais.md).

| Cidade | Bairros | Rotas | Coletas na semana | Tipo de coleta | Turno diurno (média) | Turno noturno (média) | Operadora |
|---|---:|---:|---:|---|---|---|---|
| Goiânia | 492 | 18 | 30 | Seletiva | 07:00 – 16:00 | 19:00 – 04:00 | Consórcio LimpaGyn |
| Aparecida de Goiânia | 226 | 11 | 62 | Convencional | 06:00 – 16:00 | 18:00 – 03:00 | Consórcio Aparecida Limpa |
| Trindade | 120 | 19 | 51 | Convencional | 07:00 – 16:00 | 18:00 – 03:00 | Quebec Ambiental |
| Senador Canedo | 109 | 5 | 18 | Convencional | 06:00 – 16:00 | 18:00 – 03:00 | Prefeitura de Senador Canedo |
| **Total** | **947** | **53** | **161** | | | | |

- **Dias e turnos** vêm das fontes municipais. **Nenhuma fonte informa o horário exato** de cada rota: as coletas guardam só o turno.
- A **faixa média dos turnos** foi definida pela equipe a partir das informações das operadoras e é mostrada como horário aproximado. O horário exato varia por rua; o painel permite corrigir a faixa e registrar o horário exato de uma rota quando a prefeitura divulgar.
- Cada **rota** é o grupo de bairros com **exatamente os mesmos dias e turnos** na cidade; ela não representa o trajeto do caminhão. Bairro que aparece em mais de um grupo da fonte recebe a soma dos dias (nada é descartado).
- Em Senador Canedo, os 109 bairros já cadastrados conferem com a imagem oficial (mesmas 5 rotas); as grafias com erro da imagem ("Fransciso", "Industrias", "Sitio") foram mantidas corretas como já estavam. Os horários 06:00–18:00 e 18:00–23:59 da carga antiga não vinham da prefeitura e viraram turno sem horário.

**Conta administrativa (V6):** `simul.sistema@gmail.com`, com senha combinada com a equipe. Só o hash BCrypt fica no banco, mas esse hash está no código da V6 (que não pode ser editada). Por isso, **troque a senha em produção pelo "Esqueci minha senha" logo depois do primeiro deploy** e de novo depois da apresentação.

Para promover outra conta a admin (localmente):

```sql
UPDATE usuarios SET perfil = 'ADMIN' WHERE email = 'pessoa@exemplo.com';
```

Depois, saia e entre de novo para receber um JWT com o perfil novo.

## 5. Backup e restauração

O PostgreSQL gratuito da Render **não tem backup automático e expira**. O workflow [`.github/workflows/backup.yml`](../.github/workflows/backup.yml) faz o backup:

| Etapa | Como |
|---|---|
| Quando | Todo dia às 03:17 (Brasília) e sob demanda (Actions → *Backup do banco* → *Run workflow*) |
| Cópia | `pg_dump --format=custom` do banco da Render, por conexão TLS (`sslmode=require`) |
| Teste | O dump é **restaurado** num PostgreSQL temporário e o workflow confere migrations, cidades, rotas, bairros, cronogramas, usuários e a conta administrativa; se faltar algo, falha |
| Proteção | Arquivo cifrado com GPG (AES-256) e `sha256`; o dump aberto nunca sai do runner |
| Guarda | Artefato do GitHub Actions por **30 dias** (RPO de até 24 h) |

**Segredos do repositório** (*Settings → Secrets and variables → Actions*):

- `RENDER_DB_URL`: *External Database URL* do painel do banco na Render;
- `BACKUP_PASSPHRASE`: senha da criptografia. Guarde fora do GitHub, junto com a `SIMUL_DADOS_CHAVE`.

**Restaurar** (baixe o artefato do Actions e descompacte):

```bash
sha256sum -c simul-AAAAMMDDTHHMMZ.dump.gpg.sha256             # confere se o arquivo está íntegro
gpg --decrypt simul-AAAAMMDDTHHMMZ.dump.gpg > simul.dump      # pede a BACKUP_PASSPHRASE
pg_restore --no-owner --no-privileges --clean --if-exists \
  --dbname "<URL do banco de destino>" simul.dump
```

- O banco de destino precisa da **mesma `SIMUL_DADOS_CHAVE`** do banco de origem: sem ela os e-mails restaurados não abrem e ninguém entra.
- Para migrar quando o banco gratuito expirar: crie o banco novo, restaure o último backup e troque as variáveis `DB_*` (ou `DB_URL`) do back-end.
- O GitHub desliga workflows agendados depois de 60 dias sem atividade no repositório; nesse caso, reative em *Actions*.

Backup manual (por exemplo, antes da apresentação):

```bash
pg_dump "<External Database URL>?sslmode=require" --format=custom --file simul.dump
```
