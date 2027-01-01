# Barras de menu — catálogo de opções para projetos futuros

Pedido do Gustavo em 01/01/2027: guardar as opções do reel para usar
futuramente em outros projetos. A 1ª opção foi implementada no APK Android
do PhotoHub (fonte pronta, APK aguardando o "pode gerar" dele); as demais
ficam catalogadas aqui.

**Fonte:** reel "10 barras de menu que não parecem feitas por IA", de
@jorgedaweb (Jorge Guilherme • Web | Vendas | IA), publicado em 11/12/2026 —
https://www.instagram.com/reel/Dg1AIk2sZKt/
Conferido em 01/01/2027 via instagram-cli (legenda, transcrição e texto em
tela). Nomes das opções são os do próprio reel; "quando usar" e "aplica-se
a" são leitura nossa para reuso.

## As 10 opções

### 1. Encolhe ao rolar — ✅ usada no PhotoHub Android
- **O que faz:** a barra de menu inferior encolhe (mais baixa/estreita, só
  ícones) quando o usuário rola a tela para baixo; volta ao tamanho normal
  ao rolar para cima ou chegar ao topo.
- **Quando usar:** telas com rolagem longa em que o conteúdo importa mais
  que a navegação durante a leitura; devolve espaço vertical sem esconder
  a navegação de vez.
- **Aplica-se a:** apps com abas inferiores e listas/conteúdo rolável
  (Android, iOS — no iOS 26 é nativo: `tabBarMinimizeBehavior(.onScrollDown)`,
  já usado no IPA do PhotoHub 0.2.8; no Android, lógica própria com
  histerese, ver `NavShrink.java` do PhotoHub).

### 2. Pílula flutuante
- **O que faz:** a barra inferior não encosta nas bordas; flutua como uma
  pílula arredondada sobre o conteúdo, com margem e sombra/vidro.
- **Quando usar:** visual moderno/premium, quando a barra fixa de ponta a
  ponta parece genérica; combina com fundo colorido ou foto atrás.
- **Aplica-se a:** apps mobile em geral e sites mobile de clientes
  (prospecção). O PhotoHub Android já usa card flutuante arredondado como
  barra; o iOS usa a tab bar de vidro do sistema.

### 3. Cresce e vira menu
- **O que faz:** um botãozinho embaixo que, ao tocar/deslizar, cresce e se
  expande virando o menu completo (morphing).
- **Quando usar:** quando há uma ação principal dominante e o resto é
  secundário; economiza tela e cria um momento de "uau".
- **Aplica-se a:** apps com ação central forte (criar, enviar, fotografar),
  FAB expansível, menus de ação em apps de câmera/edição.

### 4. Deslizar entre abas
- **O que faz:** trocar de aba deslizando o dedo para o lado sobre o
  conteúdo, com a barra acompanhando o gesto.
- **Quando usar:** abas vizinhas de mesmo nível que o usuário alterna com
  frequência; gesto rápido sem mirar no botão.
- **Aplica-se a:** apps com 3–5 abas de conteúdo (galerias, feeds, painéis).
  Cuidado com conflito com gestos horizontais internos (swipe em listas).

### 5. Ícone que anima — ✅ usada no PhotoHub Android e iOS (IPA 0.2.9, `symbolEffect(.bounce)`)
- **O que faz:** o ícone da aba selecionada se anima ao tocar (preenche,
  salta, desenha o traço), em vez de só trocar de cor.
- **Quando usar:** dar vida e feedback tátil-visual; reforça qual aba está
  ativa sem texto.
- **Aplica-se a:** qualquer app com abas; microinteração barata em
  SwiftUI/Compose/Material (ícones animados, Lottie, spring).

### 6. Busca embaixo
- **O que faz:** campo de busca ancorado na parte inferior da tela, perto do
  polegar, que empurra o conteúdo para cima ao focar (em vez de busca no
  topo).
- **Quando usar:** apps centrados em busca/catálogo, uso com uma mão;
  teclado e campo ficam juntos embaixo.
- **Aplica-se a:** catálogos, listas grandes, apps de compras/arquivos,
  sites mobile de clientes com busca de produtos/serviços.

### 7. Menu lateral
- **O que faz:** menu que entra pela lateral empurrando a tela (a tela
  encolhe/desliza junto, não só um overlay por cima).
- **Quando usar:** muitas seções que não cabem em abas, navegação secundária
  (conta, ajustes, ajuda) sem poluir a barra inferior.
- **Aplica-se a:** apps administrativos/painéis, apps com muitas áreas;
  em sites, menu mobile que empurra o conteúdo.

### 8. Segurar pra atalhos
- **O que faz:** pressionar e segurar uma aba abre atalhos rápidos daquela
  seção (menu contextual), sem sair da tela atual.
- **Quando usar:** ações frequentes escondidas a dois toques; usuário
  avançado ganha velocidade sem poluir a interface.
- **Aplica-se a:** apps com ações por seção (novo link, enviar foto, novo
  registro); no iOS é o menu de contexto nativo, no Android long-press.

### 9. Título que encolhe — ✅ usada no PhotoHub Android e iOS (IPA 0.2.9, large title nativo nas abas Moto/Enviar)
- **O que faz:** título grande no topo que encolhe e vira barra compacta ao
  rolar (large title → inline), mantendo contexto sem ocupar tela.
- **Quando usar:** telas de lista/detalhe com identidade forte no topo e
  rolagem longa depois.
- **Aplica-se a:** praticamente qualquer tela rolável; nativo no iOS
  (large title) e no Material 3 (top app bar que colapsa). Combina com a
  opção 1 (topo e base encolhendo juntos).

### 10. Deslizar pra voltar
- **O que faz:** gesto de deslizar de qualquer parte da tela para voltar à
  tela anterior (não só da borda).
- **Quando usar:** navegação em pilha profunda, voltar rápido com uma mão.
- **Aplica-se a:** apps com telas empilhadas (detalhes, formulários).
  Atenção: conflita com deslizar entre abas (opção 4) e com swipes em
  listas — escolher um dono para o gesto horizontal por tela.

## Combinações que funcionam juntas
- 1 + 9: topo e base encolhem ao rolar — máximo de conteúdo visível.
- 2 + 5: pílula flutuante com ícones animados — visual premium barato.
- 3 + 8: botão que cresce vira menu + segurar pra atalhos — ações sem
  barra permanente.
- Evitar 4 + 10 na mesma tela: os dois disputam o deslize horizontal.
