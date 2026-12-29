<div align="center">

  <img src="assets/logo.png" alt="Crystal Iptv Logo" width="420" />

  <h1>Crystal Iptv</h1>

  <p>
    <strong>A próxima geração de streaming de TV ao vivo, filmes e séries com uma interface cinematográfica em 4K HDR.</strong>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Resolu%C3%A7%C3%A3o-4K%20UHD%20%7C%20HDR-00D8FF?style=for-the-badge" alt="4K HDR" />
    <img src="https://img.shields.io/badge/%C3%81udio-Dolby%20Atmos-0066FF?style=for-the-badge" alt="Dolby Atmos" />
    <img src="https://img.shields.io/badge/Fluidez-50%20%7C%2060%20FPS-00D8FF?style=for-the-badge" alt="50/60 FPS" />
    <img src="https://img.shields.io/badge/UI-Crystal%20Glow-000000?style=for-the-badge&logoColor=00D8FF" alt="Crystal Glow" />
    <img src="https://img.shields.io/badge/Licen%C3%A7a-MIT-0066FF?style=for-the-badge" alt="Licença" />
  </p>

  <p>
    <a href="#-funcionalidades">Funcionalidades</a> •
    <a href="#-capturas-de-ecr%C3%A3">Capturas de Ecrã</a> •
    <a href="#-identidade-visual">Identidade Visual</a> •
    <a href="#-instala%C3%A7%C3%A3o">Instalação</a> •
    <a href="#-aviso-legal">Aviso Legal</a>
  </p>

</div>

---

## Sobre o Projeto

O **Crystal Iptv** é uma aplicação de reprodução multimédia e IPTV desenhada para oferecer uma experiência fluida, moderna e intuitiva em ecrãs grandes (Smart TV / Android TV) e desktop. Inspirado nas principais plataformas de streaming, combina zapping ultrarrápido para canais em direto com um catálogo VOD rico em metadados e um leitor avançado de alta definição.

---

## ✨ Funcionalidades

### 📺 TV em Direto
* **Zapping Rápido:** Barra horizontal de acesso imediato aos canais favoritos e mais vistos sem sair da transmissão atual.
* **Buffer & Timeshift:** Pausa, recua e avança transmissões em direto com barra de progresso temporal (`Início` / `Agora` / `Direto`).
* **Guia EPG Integrado:** Consulta a programação completa, sinopses e horários em tempo real.
* **Multi-View:** Acompanha múltiplos canais em simultâneo no mesmo ecrã.
* **Qualidade de Transmissão:** Suporte nativo para streams **4K HDR**, **Dolby Atmos** e **50/60 FPS**.
* **Áudio e Legendas:** Seleção rápida de faixas de áudio (ex.: `pt-PT`, `en`) e legendas diretamente no painel de controlo.

### 🎬 Catálogo VOD (Filmes & Séries)
* **Destaque Hero Cinematográfico:** Banner principal com sinopse, ano, géneros, classificação etária, qualidade (`FHD` / `4K` / `5.1`) e botões de ação rápida (`Assistir` e `Detalhes`).
* **Classificações Integradas:** Visualização direta das pontuações de **TMDB**, **IMDb** e **Rotten Tomatoes**.
* **Listas Dinâmicas:** Organização intuitiva por categorias (*Mais Vistos*, *Recentes*, *Ação*, *Ficção Científica*, etc.).
* **Pesquisa Global e Perfis:** Barra superior limpa com navegação rápida entre `Início`, `TV`, `Filmes` e `Séries`, pesquisa instantânea e gestão de perfis.

### ⏯️ Leitor Avançado de Filmes e Séries
* **Pré-visualização na Timeline:** Miniaturas interativas ao navegar pela barra de progresso para encontrar cenas facilmente.
* **Controlo Total:** Botões rápidos de retroceder/avançar 10s, controlo de velocidade de reprodução (`1.0x`, `1.25x`, `1.5x`, etc.) e indicador de tempo restante.
* **Seletor de Episódios e Temporadas:** Acesso direto à lista completa de episódios sem abandonar o leitor.
* **Reprodução Automática:** Cartão flutuante para o *Próximo Episódio* com contagem decrescente.
* **Diagnóstico em Tempo Real:** Indicador de estabilidade da ligação e taxa de fotogramas (`ESTÁVEL • 60 FPS`).

---

## 🖼️ Capturas de Ecrã

| Ecrã | Pré-visualização |
| :--- | :---: |
| **Início & Catálogo VOD** | <img src="assets/screenshot-home.png" alt="Catálogo VOD Crystal Iptv" width="600" /> |
| **TV em Direto & Zapping** | <img src="assets/screenshot-live.jpg" alt="TV em Direto Crystal Iptv" width="600" /> |
| **Leitor de Filmes & Séries** | <img src="assets/screenshot-player.jpg" alt="Leitor Crystal Iptv" width="600" /> |

> 💡 *Coloca as tuas imagens na pasta `assets/` com os nomes indicados acima (`logo.png`, `screenshot-home.png`, `screenshot-live.jpg` e `screenshot-player.jpg`).*

---

## 🎨 Identidade Visual

O design da interface segue o tema **Crystal Glow**, focado em elevado contraste, legibilidade em ecrãs escuros e acentos luminosos em azul elétrico e ciano.

| Elemento | Valor | Pré-visualização | Utilização |
| :--- | :--- | :---: | :--- |
| **Neon Cyan** | `#00D8FF` | ![#00D8FF](https://via.placeholder.com/16/00D8FF/000000?text=+) | Destaques, foco de seleção, estados `AO VIVO` |
| **Electric Blue** | `#0066FF` | ![#0066FF](https://via.placeholder.com/16/0066FF/000000?text=+) | Gradientes, botões primários e reflexos |
| **Deep Black** | `#000000` | ![#000000](https://via.placeholder.com/16/000000/000000?text=+) | Fundo principal para máximo contraste |
| **Tipografia** | `Exo 2` (Bold 700) | — | Títulos, cabeçalhos e branding |

---

## 🚀 Instalação

### Pré-requisitos
* **Git** instalado na tua máquina
* As tuas listas de reprodução **M3U / Xtream Codes** válidas (a app não fornece conteúdos próprios)

### Passos
```bash
# 1. Clonar o repositório
git clone [https://github.com/teu-utilizador/crystal-iptv.git](https://github.com/teu-utilizador/crystal-iptv.git)

# 2. Aceder à pasta do projeto
cd crystal-iptv

# 3. Instalar dependências
# (Substitui pelo comando da tua stack: npm install, flutter pub get, ./gradlew build, etc.)
