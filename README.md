# BOB-TV — app Android TV / Fire TV / TV Box (teste v1)

App próprio em Kotlin + ExoPlayer. Login Xtream (servidor, usuário, senha),
categorias e conteúdo ao vivo, filmes e séries com episódios — tudo do
provedor que for conectado. O volume de conteúdo é o da assinatura que
você entrar pra testar: o app não embute lista própria (lista embutida
expira, é bloqueada e não é sua).

## Montar o APK pelo GitHub (grátis, 5 min)

1. Extraia este pacote.
2. No repo `xciptv`, suba **os arquivos deste pacote** mantendo as pastas
   (na raiz: `settings.gradle.kts`, `build.gradle.kts`, `app/`, e
   `.github/workflows/build-apk.yml`).
3. Ao subir, o GitHub Actions roda sozinho (aba **Actions**). Verde =
   construiu.
4. Abra o run concluído → em **Artifacts** baixe `bobtv-debug-apk`
   (zip) → extraia → pegue o `.apk`.

Se der vermelho: abra o run, copie a primeira mensagem de erro e cole na
conversa comigo que eu corrijo o arquivo e você sobe de novo.

## Instalar pra testar

- **Fire TV/Stick:** app Downloader → URL do APK (suba o APK num link seu,
  ex: GitHub Release ou upload) → instalar. Ou ADB pelo PC.
- **TV Box Android:** pendrive com o APK + gerenciador de arquivos, ou
  Downloader igual acima.
- Libere "fontes desconhecidas" quando pedir.

## Primeiro uso

1. Abra o BOB-TV — a abertura toca o anjo (vídeo `res/raw/bob_intro.mp4`,
   o anjo batendo as asas, sem frase embaixo) e entra sozinha; OK/voltar pula.
   Enquanto o vídeo carrega, aparece a imagem do anjo (`drawable/splash_angel.png`).
2. Servidor (ex: `http://1.2.3.4:8080`), usuário e senha da assinatura
   de teste → **CONECTAR**.
3. Controle: setas navegam, OK seleciona, voltar retorna.

## Novidades da versão PRO (1.1, feita na Oficina do SEVERINO)
- **Login Xtream OU vários links M3U seus** ao mesmo tempo (um link por linha): o app baixa
  todas as listas, junta, tira duplicado e separa por grupo/categoria da lista.
- **Favoritos:** toque longo (segurar OK) num canal/filme/série guarda em ★ Favoritos.
- **Player mais teimoso:** tela fica acesa durante o vídeo e, se o stream cair, ele tenta
  reconectar 2 vezes sozinho antes de desistir.
- **EPG (base pronta):** função `epgNowNext` no Xtream.kt p/ agora/próximo dos canais ao vivo.
- O conteúdo continua sendo o da **sua** assinatura/listas: este app não embute lista de
  terceiros (lista embutida expira, é bloqueada e não é sua). Use só listas/serviços que
  você tem direito de usar.

## Novidades 1.2-pro (marca nova + controle do dono)
- **Anjo novo em tudo:** ícone quadrado do anjo (`ic_launcher.png`), banner de TV
  paisagem tela-cheia sem barra cinza (`tv_banner.png`), abertura em vídeo com o
  anjo batendo as asas **sem frasezinha embaixo** (`bob_intro.mp4`) e imagem de
  abertura (`splash_angel.png`).
- **Continuar assistindo:** o player guarda o último vídeo e onde parou; a grade
  ganha ▶ Continuar assistindo e tocar volta de onde parou. Toque longo ali limpa.
- **EPG ao vivo:** ao abrir um canal Xtream, um aviso mostra AGORA e A SEGUIR.
  Se o guia falhar, o vídeo segue normal.
- **Controle de clientes (opcional):** `License.kt` lê um `clientes.json` seu
  (`LICENSE_URL`, vazio = desligado) e bloqueia quem estiver `active:false` ou
  com `expires` vencida, com tela do anjo + mensagem. Sem rede, libera (pagante
  offline não fica trancado). Formato e passo a passo no LEIA-ME do pacote.
- **Release assinado:** o workflow monta o debug sempre e, se você cadastrar sua
  chave nos Secrets do GitHub, monta também o APK release assinado.

## Limites honestos
- Guia EPG completo em grade na tela e perfis múltiplos: próximos degraus.
- O APK debug é pra teste; o de cliente é o release assinado com a SUA chave
  (mesma chave sempre — perder a chave impede atualizar por cima).
- Canais do provedor variam: se um canal não abre, costuma ser o servidor
  dele, não o app.
