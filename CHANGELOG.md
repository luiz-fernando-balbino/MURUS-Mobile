# Changelog

Todas as mudanças relevantes do MURUS (as versões até 1.2.0 foram numeradas depois, a partir do histórico do git). O app segue [versionamento semântico](https://semver.org/lang/pt-BR/):
`MAJOR.MINOR.PATCH`, definido em `app/build.gradle.kts` (`appVersionMajor`, `appVersionMinor`, `appVersionPatch`).

## [Não lançado]

## [1.5.1] - 2026-12-06

### Adicionado
- Agentes do Claude por tela: `murus-gallery` (Galeria), `murus-finance` (Finanças), `murus-speedtest` (teste de velocidade), `murus-backup` (backup automático) e `murus-settings` (Configurações). Cada um conhece só os arquivos e as regras da sua área, para que alterações pequenas não exijam ler o projeto inteiro; `CLAUDE.md`, o fluxo obrigatório e o `murus-docs` passam a citá-los.

## [1.5.0] - 2026-12-06

### Adicionado
- Tema claro e escuro: em Configurações > Aparência, escolha Sistema (padrão), Claro ou Escuro. O app abre já no tema certo e os ícones da barra de status e de gestos acompanham. O visualizador de mídia continua sempre escuro.
- Barra de navegação flutuante, em pílula arredondada, inspirada no Google Fotos: só a aba selecionada mostra o nome, as outras mostram só o ícone.
- Versão do app, em fonte pequena e discreta, abaixo do título "MURUS" no topo.

### Alterado
- A Galeria é a tela de abertura; a ordem das abas é Galeria, Finanças, Conexão.
- Configurações saiu da barra inferior e abre pela engrenagem no canto superior.

## [1.4.0] - 2026-12-06

### Adicionado
- Agentes do Claude: `murus-docs` (documentação) e o fluxo obrigatório em `.claude/fluxo-obrigatorio.md` (versão, CHANGELOG e contexto do agente a cada commit aceito); agentes `murus-design`, `murus-server` e `murus-app-security` atualizados.
- Backup automático, status ao vivo: um cartão na Galeria e na seção de backup mostra o que está acontecendo, com barra de progresso e "Enviando N de M" enquanto envia, "Aguardando Wi-Fi", "Em dia · verificado há 2 min" ou o motivo de uma parada. Notificação de resultado ao terminar ("Backup concluído: N arquivos"), de "Backup verificado" quando você pede e não há nada novo, e de problemas que pedem ação (token, endereço, permissão). A notificação de envio mostra o progresso "N de M". "Fazer backup agora" não interrompe um envio em andamento.
- Backup automático, acesso parcial: avisa quando o Android liberou só algumas fotos (Android 14+), caso em que fotos novas não entram no backup, e oferece abrir as configurações do Android.
- Backup automático: nas configurações, liga o envio em segundo plano das fotos e vídeos do celular para o servidor (WorkManager, a cada hora e ao ligar). Só no Wi-Fi por padrão, com opção de incluir o que já existe no celular. Pede acesso às fotos (e à notificação), mostra uma notificação enquanto envia e registra a última verificação e o motivo de qualquer parada. Uma marca d'água evita enviar o mesmo arquivo duas vezes; formatos não suportados são pulados e falhas de rede ou token param e retomam do mesmo ponto. O estado do backup fica fora do backup do Android.
- Galeria: apagar mídias do servidor (definitivo). Toque longo seleciona vários itens, e o visualizador tem o botão "Apagar". Há confirmação antes, aviso de progresso e de falhas, e os itens apagados somem da tela na hora. Requer o backend com `DELETE /media/file/...`.
- Galeria: botão "Enviar" para mandar fotos e vídeos ao servidor (`POST /media/upload`). Usa o seletor de fotos do sistema (sem pedir permissão de armazenamento), envia um arquivo por vez em streaming, mostra o progresso com opção de cancelar e um resumo no fim. Formatos não suportados são barrados no app; token recusado, rede fora do ar, disco indisponível ou limite de requisições interrompem o lote. A galeria recarrega ao terminar.
- Agentes de segurança do Claude: `murus-app-security` (app) e `murus-server-security` (backend e servidor).
- Galeria: nova aba com as fotos e vídeos do servidor MURUS em grade agrupada por mês, filtros (tudo/fotos/vídeos), carregamento por páginas ao rolar, puxar para atualizar e visualizador em tela cheia com zoom (pinça e toque duplo). Imagens com cache em disco (Coil). A reprodução de vídeos fica para uma próxima versão.
- Servidor MURUS: campo "Token de acesso" nas configurações. O token é guardado criptografado (Android Keystore) e enviado como `Authorization: Bearer` em todas as chamadas, como exige o backend 0.2.0.
- Cliente da API: modelo do novo formato de `GET /media/list` (`{ total, limit, offset, items }`) e função `listMedia` com paginação e filtro por tipo, base para a futura galeria.

### Alterado
- "Testar conexão" agora verifica `/health` e o token separadamente e informa token recusado ou disco de mídias indisponível.

### Corrigido
- Servidor MURUS: um novo teste feito mais de 5 s depois do anterior falhava como "servidor inacessível" (conexão ociosa já fechada pelo servidor).

## [1.3.0] - 2026-11-28

### Adicionado
- Finanças: cor para cada pessoa, escolhida no cadastro. Os gastos e o resumo "Por pessoa" mostram a cor de quem gastou.
- Finanças: gráfico de barras dos gastos por mês (meses anteriores, atual e projeções), aberto pelo ícone no card "Total do mês".
- Versão do app exibida no canto inferior esquerdo e versionamento semântico no build.

## [1.2.0] - 2026-10-28

### Adicionado
- Finanças: renda, investimento, renda final e saldo líquido do mês, com lançamentos recorrentes.

### Alterado
- Visual minimalista executivo no lugar do liquid glass.

## [1.1.0] - 2026-10-20

### Adicionado
- Finanças: módulo local com cartões, faturas, parcelas e visão mensal.

## [1.0.0] - 2026-10-19

### Adicionado
- Teste de velocidade, configurações e idiomas (português, inglês e espanhol).
