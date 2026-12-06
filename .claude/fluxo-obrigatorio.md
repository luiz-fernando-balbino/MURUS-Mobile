# Fluxo obrigatório de alterações (MURUS Mobile)

Vale para **toda** alteração que o usuário aceitar e mandar commitar. Não é opcional e não
espera pedido: faz parte do mesmo commit.

## Regra
Ao commitar uma alteração aceita, faça **junto, no mesmo commit**:
1. **Versionar o app** (versão + `CHANGELOG.md`).
2. **Atualizar o contexto do agente respectivo** (e o `CLAUDE.md`, se a estrutura, as rotas ou os comandos mudaram).

Commit sem esses dois passos está incompleto. Se o usuário pedir "commit e push", os passos
entram antes do commit; avise-o do que foi feito no resumo.

## Passo a passo
1. **Veja o que mudou:** `git status` e `git diff` (inclua arquivos novos).
2. **Escolha o nível da versão** (semver, em `app/build.gradle.kts`):
   | Nível | Quando | Exemplo |
   |---|---|---|
   | MAIOR (`appVersionMajor`) | quebra compatibilidade (dados locais sem migração, backend incompatível) | 1.x → 2.0.0 |
   | MENOR (`appVersionMinor`, zera a correção) | funcionalidade nova | 1.3.0 → 1.4.0 |
   | CORREÇÃO (`appVersionPatch`) | bug, texto, visual, dependência, documentação | 1.4.0 → 1.4.1 |
   Na dúvida, o menor nível, e diga ao usuário qual escolheu e por quê.
   O `versionCode` é calculado (`major*10000 + minor*100 + patch`); não edite à mão.
3. **Altere a versão** em `app/build.gradle.kts` (`appVersionMajor/Minor/Patch`).
4. **CHANGELOG.md:** a seção `## [Não lançado]` vira `## [X.Y.Z] - AAAA-MM-DD` (data de hoje) e uma `## [Não lançado]` vazia fica acima. Se a alteração do commit ainda não está descrita, descreva antes, pelo que o usuário percebe.
5. **Atualize o contexto do agente respectivo** (tabela abaixo): o que mudou de comportamento, arquivo, rota, permissão ou padrão visual que o agente precisa saber. Remova o que ficou falso.
6. **Compile e teste** antes de commitar: `./gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest`.
7. **Commit** com todos os arquivos juntos (código + versão + CHANGELOG + contexto). Mensagem no estilo `feat: …` / `fix: …`, em português.

## Qual agente atualizar
| A alteração mexeu em… | Atualize |
|---|---|
| Telas, componentes, cores, tipografia, textos de UI, acessibilidade | `.claude/agents/murus-design.md` |
| Rotas do backend usadas pelo app, deploy, erros do servidor, operação | `.claude/agents/murus-server.md` |
| Token, rede, permissões, manifesto, dados locais, upload/backup/exclusão, dependências | `.claude/agents/murus-app-security.md` |
| CHANGELOG, README, CLAUDE.md, estrutura dos agentes ou deste fluxo | `.claude/agents/murus-docs.md` |
| Galeria (`gallery/`, listagem, envio ou exclusão manual, visualizador) | `.claude/agents/murus-gallery.md` |
| Finanças (`finance/`, regras de fatura/parcela, banco Room) | `.claude/agents/murus-finance.md` |
| Teste de velocidade e aba Conexão (`speedtest/`, `ui/connection/`) | `.claude/agents/murus-speedtest.md` |
| Backup automático (`backup/`) | `.claude/agents/murus-backup.md` |
| Configurações (`ui/settings/`, preferências, idioma, endereço e token) | `.claude/agents/murus-settings.md` |
Se mexeu em mais de uma área, atualize cada agente correspondente. Se nenhum agente é
afetado, escreva isso no resumo (não invente atualização). Mudança que altere a estrutura de
pastas, as rotas ou os comandos também atualiza o `CLAUDE.md`.

## Quem faz
Você mesmo, ou o agente `murus-docs` (especialista em documentação) quando a atualização for
grande. O responsável pelo commit confere o resultado.

## Exceções
- Commit só de documentação ou de `.claude/`: versão CORREÇÃO e CHANGELOG, se o usuário não disser o contrário.
- Commit parcial/intermediário que o usuário disser que **não** é uma entrega ("só salvar"): pergunte se quer versionar agora; sem resposta, deixe o item em "Não lançado".
- Nunca coloque token, IP, usuário ou caminho do servidor nos arquivos de contexto (repositório público); isso vai em `*.local.md`.
