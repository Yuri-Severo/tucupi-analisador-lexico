import React from "react";
import { COR, MONO } from "./tema";

export type EstadoToken = "normal" | "consumido" | "tentativa" | "devolvido" | "erro" | "aceito";

const CORES: Record<EstadoToken, { fundo: string; texto: string; borda: string }> = {
  normal: { fundo: COR.painel, texto: COR.suave, borda: COR.linha },
  consumido: { fundo: "#24463A", texto: COR.creme, borda: COR.verde },
  tentativa: { fundo: "#4A3D17", texto: COR.creme, borda: COR.amarelo },
  devolvido: { fundo: "#3A2620", texto: "#C9A497", borda: COR.ferrugem },
  erro: { fundo: "#5A2420", texto: COR.creme, borda: COR.vermelho },
  aceito: { fundo: "#24463A", texto: COR.creme, borda: COR.verde },
};

const TAM = 24; // fonte dos tokens
const LARG_CAR = TAM * 0.6;
const PAD = 10;
const GAP = 8;

/** Largura de cada token e posicao x do inicio de cada um (layout fixo, para o cursor deslizar). */
export const layoutFita = (tokens: string[]) => {
  const larguras = tokens.map((t) => Math.max(t.length, 1) * LARG_CAR + PAD * 2);
  const xs: number[] = [];
  let x = 0;
  for (const l of larguras) {
    xs.push(x);
    x += l + GAP;
  }
  // posicao n = $ (fim)
  xs.push(x);
  larguras.push(LARG_CAR + PAD * 2);
  return { larguras, xs, total: x + LARG_CAR + PAD * 2 };
};

/**
 * Fita com os tokens e um cursor (posicao fracionaria, para animar) embaixo do
 * token atual. A posicao n representa o fim da entrada ($).
 */
export const FitaDeTokens: React.FC<{
  tokens: string[];
  cursor: number;
  estado: (i: number) => EstadoToken;
  corCursor?: string;
  rotuloCursor?: string;
  marcas?: { pos: number; texto: string; cor: string }[];
}> = ({ tokens, cursor, estado, corCursor = COR.amarelo, rotuloCursor, marcas = [] }) => {
  const { larguras, xs, total } = layoutFita(tokens);
  const i0 = Math.max(0, Math.min(Math.floor(cursor), tokens.length));
  const i1 = Math.min(i0 + 1, tokens.length);
  const f = cursor - i0;
  const cx = (xs[i0] + larguras[i0] / 2) * (1 - f) + (xs[i1] + larguras[i1] / 2) * f;

  return (
    <div style={{ position: "relative", width: total, height: 150 }}>
      {[...tokens, "$"].map((t, i) => {
        const e: EstadoToken = i === tokens.length ? (estado(i) === "normal" ? "normal" : estado(i)) : estado(i);
        const c = CORES[e];
        return (
          <div
            key={i}
            style={{
              position: "absolute",
              left: xs[i],
              top: 30,
              width: larguras[i],
              height: 56,
              borderRadius: 10,
              background: c.fundo,
              border: `2px solid ${c.borda}`,
              color: c.texto,
              fontFamily: MONO,
              fontSize: TAM,
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              boxSizing: "border-box",
            }}
          >
            {t}
            <div
              style={{
                position: "absolute",
                top: -28,
                fontSize: 15,
                color: COR.suave,
                fontFamily: MONO,
              }}
            >
              {i}
            </div>
          </div>
        );
      })}
      {marcas.map((m, k) => (
        <div
          key={k}
          style={{
            position: "absolute",
            left: xs[m.pos] - 3,
            top: 22,
            width: 6,
            height: 112,
            background: m.cor,
            borderRadius: 3,
          }}
        >
          <div
            style={{
              position: "absolute",
              top: 116,
              left: -40,
              width: 200,
              fontFamily: MONO,
              fontSize: 20,
              color: m.cor,
              whiteSpace: "nowrap",
            }}
          >
            {m.texto}
          </div>
        </div>
      ))}
      <div
        style={{
          position: "absolute",
          left: cx - 16,
          top: 92,
          width: 0,
          height: 0,
          borderLeft: "16px solid transparent",
          borderRight: "16px solid transparent",
          borderBottom: `22px solid ${corCursor}`,
        }}
      />
      {rotuloCursor ? (
        <div
          style={{
            position: "absolute",
            left: cx - 150,
            width: 300,
            top: 116,
            textAlign: "center",
            fontFamily: MONO,
            fontSize: 20,
            color: corCursor,
          }}
        >
          {rotuloCursor}
        </div>
      ) : null}
    </div>
  );
};
