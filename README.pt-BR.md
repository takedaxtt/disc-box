# DISC BOX

**by Takedaxtt**

Conecte seu Xbox 360 ao Discord pelo celular e mostre, automaticamente, o jogo que você está jogando — com o cabeçalho oficial **“Jogando no Xbox”**, o símbolo do Xbox, a capa real do jogo, sua gamertag, seu Gamerscore e o modelo da placa do console.

> [!IMPORTANT]
> **Login oficial, sem token privado.** O DISC BOX usa o login **OAuth oficial do Discord**. Ele **nunca** pede, usa ou armazena o token privado da sua conta do Discord. Se algum aplicativo pedir esse token, não informe: ele dá acesso total à sua conta.

<p align="center">
  <img src="IMG_20261228_094959.jpg" width="180" />
  <img src="IMG_20261228_095022.jpg" width="180" />
  <img src="IMG_20261228_095039.jpg" width="180" />
  <img src="IMG_20261228_210028.jpg" width="180" />
</p>

<p align="center">
  <a href="https://github.com/takedaxtt/disc-box/releases/latest">
    <img src="https://img.shields.io/badge/Baixar%20APK%20mais%20recente-v2.0-107C10?style=for-the-badge&logo=android&logoColor=white" alt="Baixar APK mais recente" />
  </a>
</p>

## O que ele faz

- **Presença automática no Discord** — ao iniciar o monitoramento, sua atividade mostra “Jogando no Xbox”, o nome e a capa do jogo, a placa do console, sua gamertag e seu Gamerscore, com o cronômetro contando desde o início real da sessão. Parar o monitoramento, fechar o app ou usar o botão de parar na notificação encerra a atividade na hora.
- **Primeira abertura guiada** — na primeira vez, um tour em tela cheia apresenta as principais abas do app, arrastando para o lado. Dá para pular e ele não aparece de novo.
- **Início que fala a verdade** — o card do console muda conforme o estado real: aceso e “Conectado ao Xbox 360” quando está monitorando; apagado e “Xbox 360 desligado” quando não está. Gamerscore com Ring of Light, sequência de dias com os pontinhos da semana, últimos jogos, gráfico da semana e seu resumo, em visual preto com neon verde.
- **Capas Box-3D** — capas foto-reais em estilo estojo 3D em todo o app, leves e sem travar. Jogos sem contracapa mostram só a frente, no mesmo ângulo das demais.
- **Estatísticas** — seu tempo e seus jogos organizados, sem entradas fantasmas.
- **Arquivos** — gerenciador completo entre o celular e o Xbox via FTP: navegar, copiar, recortar, colar, renomear, excluir, criar pastas e transferir arquivos nos dois sentidos.
- **Comunidade** — novidades e canais focados em Xbox 360, com aviso de itens novos.
- **Intro de abertura** — o ícone do app surge em fade sobre o fundo preto, rápido e sem enrolação, direto para a tela inicial.

## Como funciona

1. Instale o app no Android.
2. Faça login com o **OAuth oficial do Discord** — a tela de autorização é do próprio Discord. A sessão fica salva, então você não precisa fazer login toda vez.
3. Conecte o app ao seu Xbox 360 desbloqueado e inicie o monitoramento.
4. Abra um jogo no console: sua atividade no Discord atualiza sozinha, com capa e cronômetro.

## Requisitos

- Android
- Xbox 360 desbloqueado (exploit), acessível pela rede local
- Conta do Discord

## Perguntas frequentes

**Preciso conectar minha conta do Discord para aparecer “Jogando no Xbox”?**
Sim. É a autorização OAuth oficial que permite o app publicar a atividade no seu perfil. Sem conectar, o app monitora o console, mas nada aparece no Discord. Depois de conectar uma vez, a sessão é restaurada automaticamente ao abrir o app.

**Fechei o app e a atividade continuou no Discord. E agora?**
Fechar o app normalmente, parar o monitoramento ou usar o botão de parar na notificação limpa a atividade na hora. Só há um caso sem limpeza imediata: **forçar a parada** do app (ou desinstalá-lo) com a atividade ativa — aí ela expira sozinha em cerca de 20 minutos, prazo definido pelo Discord.

**Instalei o app e veio com dados de outra pessoa?**
Não. Uma instalação nova começa zerada: sem jogos, sem estatísticas, sem perfil. Seu perfil e seu Gamerscore vêm do **seu** console quando você monitora. Backup dos dados é só manual, quando você quiser — nada é restaurado automaticamente.

**O monitoramento ou o FTP pararam de responder. O que faço?**
Reinicie o Xbox 360 e tente de novo. Na maioria dos casos, isso resolve.

> [!WARNING]
> O DISC BOX está em desenvolvimento ativo e pode conter bugs. Se encontrar algum, abra uma issue contando o que aconteceu.

## Em desenvolvimento

- Leitor de conquistas dentro do app (os dados dos perfis já foram decodificados e validados; a leitura no app está a caminho).

## Segurança e privacidade

- Autenticação **somente** pelo OAuth oficial do Discord — nenhum token privado de conta é solicitado ou utilizado.
- O DISC BOX é um projeto independente, feito por fã. Não é afiliado à Microsoft nem ao Discord. Xbox é marca da Microsoft; Discord é marca do Discord Inc.

## Licença

A definir pelo autor.
