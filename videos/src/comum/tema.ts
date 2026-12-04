import { loadFont as carregarSans } from "@remotion/google-fonts/Inter";
import { loadFont as carregarMono } from "@remotion/google-fonts/JetBrainsMono";
import dados from "../dados07.json";

// Paleta da apresentacao "Tucupi" no Canva (fundo verde-escuro, amarelo, ferrugem, creme).
export const COR = {
  fundo: "#13201C",
  painel: "#1C2D27",
  linha: "#2E443B",
  creme: "#F4EFE4",
  suave: "#A9B5AE",
  amarelo: "#E2B33C",
  ferrugem: "#C25A36",
  verde: "#7CC38A",
  vermelho: "#E5675A",
  azul: "#7FB3D5",
};

export const { fontFamily: SANS } = carregarSans("normal", {
  weights: ["400", "600", "800"],
  subsets: ["latin"],
});
export const { fontFamily: MONO } = carregarMono("normal", {
  weights: ["400", "700"],
  subsets: ["latin"],
});

export const FPS = 30;

/** Os 24 tokens reais do exemplo 07 (mesma lista que os tres metodos recebem). */
export const TOKENS: string[] = dados.tokens;

/** Posicao na entrada depois de cada evento do backtracking real ("c" = consumiu, "v" = voltou). */
export const SERIE_BACKTRACKING = dados.serieBacktracking as [number, string][];

/** Celulas nao vazias da tabela CYK real: T[i..j] e seus nao terminais. */
export const CELULAS_CYK = dados.cyk as { i: number; j: number; nt: string[] }[];

export const PROGRAMA_07 = `programa Demo;
funcao principal() -> inteiro {
    se (x > 0) {
        mostrar(x);
    }
}`;
