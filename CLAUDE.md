# MURUS Mobile — contexto para o Claude

App Android nativo do **MURUS**: teste de velocidade, finanças pessoais e cliente da
nuvem privada MURUS (backup e galeria de fotos/vídeos num servidor doméstico acessado
pelo Tailscale). Código e comentários em **português**; a UI tem pt, en e es.

## Stack
- Kotlin + Jetpack Compose (Material 3), minSdk 24, targetSdk 36, Java 17.
- Injeção de dependências **manual** em `AppContainer.kt` (ViewModels recebem tudo pelo construtor; cada tela tem uma `*ViewModelFactory`).
- Persistência: Room (módulo de finanças, esquemas versionados em `app/schemas/`) e um único DataStore (`data/MurusDataStore.kt`).
- Rede: OkHttp (`network/HttpClients.kt` é o cliente base compartilhado). JSON com `org.json` (já vem no Android; nos testes JVM entra como `testImplementation`).
- Imagens remotas: Coil 3 (galeria).

## Estrutura (`app/src/main/java/com/luizfb/myapplication/`)
- `ui/navigation/MurusApp.kt` — abas da barra inferior (`TopLevelDestination`). Nova aba = nova entrada no enum + `when` em `MurusApp`.
- `ui/<tela>/` — tela Compose + ViewModel + Factory. `ui/components/` — componentes e `MurusIcons` (ícones opcionais, `null` = só texto). `ui/theme/` — cores (`MurusBlue`, `MurusCyan`, `StatusBad`…).
- `network/MurusApiClient.kt` — cliente do backend MURUS. `network/MediaModels.kt` — modelo de `/media/list`.
- `data/ServerPreferences.kt` — endereço do servidor e token (criptografado via `data/TokenCipher.kt`, Android Keystore).
- `finance/` — módulo financeiro em camadas (`data`, `domain`, `ui`). `speedtest/` — motor do teste de velocidade (Cloudflare).

## Backend MURUS (repo separado: `MURUS-BACKEND`, NestJS 11)
- Todas as rotas exigem `Authorization: Bearer <API_TOKEN>`, exceto `GET /health`.
- `GET /media/list?limit&offset&type=image|video` → `{ total, limit, offset, items[] }`; cada item tem `url` (`/media/file/ANO/MES/<uuid>.<ext>`), `type`, `size`, `uploadedAt` (ISO 8601), `period` (YYYY-MM).
- `GET /media/file/...` entrega o arquivo com suporte a `Range` (vídeo). `POST /media/upload` (multipart, campo `file`).
- Erros relevantes: 401 token, 413 arquivo grande, 415 formato, 429 limite de requisições, 503 disco indisponível.
- O Node fecha conexões ociosas após 5 s: o cliente usa `retryOnConnectionFailure(true)` — não remover.
- Para dúvidas ou operações no servidor (deploy, logs, PM2, disco), use o agente **`murus-server`**.

## Design
Estilo "minimalista executivo": fundo preto, superfícies planas com borda fina, azul como
único destaque, sem gradientes nem sombras. Use os tokens de `ui/theme/` e os componentes de
`ui/components/`. Para criar ou revisar telas, componentes, cores, tipografia ou acessibilidade,
use o agente **`murus-design`**.

## Convenções
- Todo texto visível vai em `res/values/strings.xml` **e** `values-pt` e `values-es`. Nada de texto fixo em Compose.
- Versão em `app/build.gradle.kts` (`appVersionMajor/Minor/Patch`); registre mudanças no `CHANGELOG.md` (seção "Não lançado" até publicar).
- Testes unitários em `app/src/test` (JUnit 4). Lógica de domínio e parsing devem ter teste.
- Branch de trabalho: `dev`. Commits no estilo `feat: …`, `fix: …`, em português.
- **Repositório público**: nunca versionar token, IP/usuário do servidor, `local.properties`, keystores ou `.env`. Detalhes de infraestrutura ficam em arquivos `*.local.md` (ignorados pelo git).

## Comandos (Windows; use `./gradlew.bat`)
- Compilar e testar: `./gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest`
- APK debug: `./gradlew.bat :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Instalar no celular via USB: `<sdk>/platform-tools/adb.exe install -r app/build/outputs/apk/debug/app-debug.apk` (o SDK está em `local.properties`, `sdk.dir`).
