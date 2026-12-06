# MURUS Mobile — contexto para o Claude

@.claude/fluxo-obrigatorio.md

App Android nativo do **MURUS**: teste de velocidade, finanças pessoais e cliente da
nuvem privada MURUS (backup e galeria de fotos/vídeos num servidor doméstico acessado
pelo Tailscale). Código e comentários em **português**; a UI tem pt, en e es.

## Stack
- Kotlin + Jetpack Compose (Material 3), minSdk 24, targetSdk 36, Java 17.
- Injeção de dependências **manual** em `AppContainer.kt` (ViewModels recebem tudo pelo construtor; cada tela tem uma `*ViewModelFactory`).
- Persistência: Room (módulo de finanças, esquemas versionados em `app/schemas/`) e **dois** DataStores: `murus_settings` (`data/MurusDataStore.kt`, entra no backup do Android) e `murus_backup` (`backup/BackupPreferences.kt`, de propósito fora do backup do Android).
- Segundo plano: WorkManager (`androidx.work`) para o backup automático, com serviço em primeiro plano `dataSync`.
- Rede: OkHttp (`network/HttpClients.kt` é o cliente base compartilhado). JSON com `org.json` (já vem no Android; nos testes JVM entra como `testImplementation`).
- Imagens remotas: Coil 3 (galeria).

## Estrutura (`app/src/main/java/com/luizfb/myapplication/`)
- `ui/navigation/MurusApp.kt` — abas da barra inferior flutuante (`TopLevelDestination`: Galeria, Finanças, Conexão; Configurações abre pela engrenagem do topo). Nova aba = nova entrada no enum + `when` em `MurusApp`. Tema claro/escuro/sistema em `ui/theme/` (tokens `@Composable`).
- `ui/<tela>/` — tela Compose + ViewModel + Factory. `ui/components/` — componentes e `MurusIcons` (ícones opcionais, `null` = só texto). `ui/theme/` — cores (`MurusBlue`, `MurusCyan`, `StatusBad`…).
- `network/MurusApiClient.kt` — cliente do backend MURUS. `network/MediaModels.kt` — modelo de `/media/list`.
- `data/ServerPreferences.kt` — endereço do servidor e token (criptografado via `data/TokenCipher.kt`, Android Keystore).
- `gallery/` — aba Galeria: `GalleryScreen`/`GallerySections`/`GalleryViewModel`, visualizador (`MediaViewer`), envio (`MediaUploader`) e exclusão (`MediaRemover`); `MediaSource` lê a listagem do servidor.
- `backup/` — backup automático: `BackupScheduler`/`BackupWorker` (WorkManager), `BackupRunner` (lógica testável), `MediaStoreScanner` (lê as mídias do celular), `BackupPreferences` (marca d'água), `BackupMonitor` (status ao vivo), `BackupStatusUi`.
- `finance/` — módulo financeiro em camadas (`data`, `domain`, `ui`). `speedtest/` — motor do teste de velocidade (Cloudflare).

## Backend MURUS (repo separado: `MURUS-BACKEND`, NestJS 11)
- Todas as rotas exigem `Authorization: Bearer <API_TOKEN>`, exceto `GET /health`.
- `GET /media/list?limit&offset&type=image|video` → `{ total, limit, offset, items[] }`; cada item tem `url` (`/media/file/ANO/MES/<uuid>.<ext>`), `type`, `size`, `uploadedAt` (ISO 8601), `period` (YYYY-MM).
- `GET /media/file/...` entrega o arquivo com suporte a `Range` (vídeo). `POST /media/upload` (multipart, campo `file`). `DELETE /media/file/ANO/MES/<uuid>.<ext>` apaga de forma **definitiva** (204; 404 não existe; 400 caminho inválido).
- Erros relevantes: 401 token, 413 arquivo grande, 415 formato, 429 limite de requisições, 503 disco indisponível.
- O Node fecha conexões ociosas após 5 s: o cliente usa `retryOnConnectionFailure(true)` — não remover.
- Para dúvidas ou operações no servidor (deploy, logs, PM2, disco), use o agente **`murus-server`**.

## Agentes (`.claude/agents/`)
- `murus-design` — telas, componentes, cores, tipografia, acessibilidade.
- `murus-server` — operação do servidor e deploy do backend.
- `murus-app-security` — segurança do app (token, rede, permissões, backup, exclusão).
- `murus-docs` — documentação (CHANGELOG, CLAUDE.md, contexto dos agentes, versionamento).
- **Especialistas por tela** — para mudança localizada ou pequena, chame o da área em vez de ler o projeto inteiro; cada um tem o mapa dos seus arquivos, as regras e os testes:
  - `murus-gallery` — aba Galeria (`gallery/`, listagem/envio/exclusão em `network/`).
  - `murus-finance` — aba Finanças (`finance/`, Room, regras de fatura e parcela).
  - `murus-speedtest` — teste de velocidade, aba Conexão (`speedtest/`, `ui/connection/`).
  - `murus-backup` — backup automático em segundo plano (`backup/`).
  - `murus-settings` — tela de Configurações (`ui/settings/`, preferências em `data/`, idioma).
  - Navegação ainda não tem especialista próprio: leia os arquivos citados em "Estrutura".
- Segurança do backend e do servidor: `murus-server-security`, no repositório do backend.
- Alterou algo que vai ser commitado? Siga o **fluxo obrigatório** importado no topo deste arquivo (versão + CHANGELOG + contexto do agente respectivo, no mesmo commit).

## Design
Estilo "minimalista executivo": fundo preto, superfícies planas com borda fina, azul como
único destaque, sem gradientes nem sombras. Use os tokens de `ui/theme/` e os componentes de
`ui/components/`. Para criar ou revisar telas, componentes, cores, tipografia ou acessibilidade,
use o agente **`murus-design`**.

## Convenções
- Todo texto visível vai em `res/values/strings.xml` **e** `values-pt` e `values-es`. Nada de texto fixo em Compose.
- Versão em `app/build.gradle.kts` (`appVersionMajor/Minor/Patch`); registre mudanças no `CHANGELOG.md`. Ao commitar uma alteração aceita, versione e atualize o agente respectivo no mesmo commit (ver `.claude/fluxo-obrigatorio.md`).
- Testes unitários em `app/src/test` (JUnit 4). Lógica de domínio e parsing devem ter teste.
- Branch de trabalho: `dev`. Commits no estilo `feat: …`, `fix: …`, em português.
- **Repositório público**: nunca versionar token, IP/usuário do servidor, `local.properties`, keystores ou `.env`. Detalhes de infraestrutura ficam em arquivos `*.local.md` (ignorados pelo git).

## Comandos (Windows; use `./gradlew.bat`)
- Compilar e testar: `./gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest`
- APK debug: `./gradlew.bat :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Instalar no celular via USB: `<sdk>/platform-tools/adb.exe install -r app/build/outputs/apk/debug/app-debug.apk` (o SDK está em `local.properties`, `sdk.dir`).
