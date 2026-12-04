import React from "react";
import { AbsoluteFill, Easing, Interactive, interpolate, useCurrentFrame, useVideoConfig } from "remotion";
import { COR, MONO, SANS } from "./tema";

/** Entrada suave (opacidade + deslocamento) a partir de `inicio` (em frames). */
export const entrada = (frame: number, inicio: number, dur = 18) => ({
  opacity: interpolate(frame, [inicio, inicio + dur], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.16, 1, 0.3, 1),
  }),
  translate: interpolate(frame, [inicio, inicio + dur], ["0px 30px", "0px 0px"], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.16, 1, 0.3, 1),
  }),
});

/** Saida em fade nos ultimos frames da cena. */
export const saida = (frame: number, duracao: number) =>
  interpolate(frame, [duracao - 12, duracao], [1, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

export const Fundo: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const frame = useCurrentFrame();
  const { durationInFrames } = useVideoConfig();
  return (
    <AbsoluteFill
      style={{
        backgroundColor: COR.fundo,
        fontFamily: SANS,
        color: COR.creme,
      }}
    >
      <AbsoluteFill style={{ opacity: saida(frame, durationInFrames) }}>{children}</AbsoluteFill>
    </AbsoluteFill>
  );
};

/** Cabecalho fixo das cenas: rotulo pequeno + titulo. */
export const Cabecalho: React.FC<{ rotulo: string; titulo: string }> = ({ rotulo, titulo }) => {
  const frame = useCurrentFrame();
  return (
    <div style={{ position: "absolute", left: 110, top: 70, ...entrada(frame, 0) }}>
      <div style={{ fontSize: 26, letterSpacing: 4, color: COR.amarelo, fontWeight: 600 }}>{rotulo}</div>
      <div style={{ fontSize: 64, fontWeight: 800, marginTop: 6 }}>{titulo}</div>
    </div>
  );
};

/** Cena de abertura de cada video. */
export const CenaTitulo: React.FC<{ numero: string; titulo: string; ideia: string; detalhe: string }> = ({
  numero,
  titulo,
  ideia,
  detalhe,
}) => {
  const frame = useCurrentFrame();
  return (
    <Fundo>
      <AbsoluteFill style={{ justifyContent: "center", paddingLeft: 140, paddingRight: 500 }}>
        <Interactive.Div
          name="Numero"
          style={{ fontSize: 30, letterSpacing: 6, color: COR.amarelo, fontWeight: 600, ...entrada(frame, 0) }}
        >
          {numero}
        </Interactive.Div>
        <Interactive.Div
          name="Titulo"
          style={{ fontSize: 104, fontWeight: 800, lineHeight: 1.05, marginTop: 16, ...entrada(frame, 8) }}
        >
          {titulo}
        </Interactive.Div>
        <Interactive.Div
          name="Ideia"
          style={{ fontSize: 46, color: COR.amarelo, marginTop: 36, fontWeight: 600, ...entrada(frame, 22) }}
        >
          {ideia}
        </Interactive.Div>
        <Interactive.Div
          name="Detalhe"
          style={{ fontSize: 34, color: COR.suave, marginTop: 20, lineHeight: 1.4, ...entrada(frame, 34) }}
        >
          {detalhe}
        </Interactive.Div>
      </AbsoluteFill>
      <div
        style={{
          position: "absolute",
          right: 0,
          top: 0,
          bottom: 0,
          width: 360,
          background: COR.amarelo,
          translate: interpolate(frame, [0, 24], ["360px 0px", "0px 0px"], {
            extrapolateLeft: "clamp",
            extrapolateRight: "clamp",
            easing: Easing.bezier(0.16, 1, 0.3, 1),
          }),
        }}
      >
        <div
          style={{
            position: "absolute",
            left: 90,
            bottom: 140,
            width: 180,
            height: 180,
            borderRadius: 90,
            background: COR.ferrugem,
            scale: interpolate(frame, [14, 40], [0, 1], {
              extrapolateLeft: "clamp",
              extrapolateRight: "clamp",
              easing: Easing.spring({ damping: 14 }),
            }),
          }}
        />
      </div>
    </Fundo>
  );
};

/** Cena final com os numeros reais da execucao. */
export const CenaNumeros: React.FC<{
  titulo: string;
  numeros: { valor: string; rotulo: string; cor?: string }[];
  rodape: string;
}> = ({ titulo, numeros, rodape }) => {
  const frame = useCurrentFrame();
  return (
    <Fundo>
      <AbsoluteFill style={{ justifyContent: "center", alignItems: "center" }}>
        <div style={{ fontSize: 60, fontWeight: 800, ...entrada(frame, 0) }}>{titulo}</div>
        <div style={{ display: "flex", gap: 40, marginTop: 70 }}>
          {numeros.map((n, k) => (
            <div
              key={k}
              style={{
                width: 360,
                padding: "40px 20px",
                borderRadius: 24,
                background: COR.painel,
                border: `2px solid ${COR.linha}`,
                textAlign: "center",
                ...entrada(frame, 12 + k * 8),
              }}
            >
              <div style={{ fontSize: 96, fontWeight: 800, color: n.cor ?? COR.amarelo }}>{n.valor}</div>
              <div style={{ fontSize: 30, color: COR.suave, marginTop: 8 }}>{n.rotulo}</div>
            </div>
          ))}
        </div>
        <div
          style={{
            fontSize: 30,
            color: COR.suave,
            marginTop: 70,
            fontFamily: MONO,
            ...entrada(frame, 12 + numeros.length * 8 + 10),
          }}
        >
          {rodape}
        </div>
      </AbsoluteFill>
    </Fundo>
  );
};

/** Indice do passo atual dada a lista de duracoes (em frames). */
export const passoAtual = (frame: number, duracoes: number[]) => {
  let acc = 0;
  for (let k = 0; k < duracoes.length; k++) {
    if (frame < acc + duracoes[k]) {
      return { k, local: frame - acc };
    }
    acc += duracoes[k];
  }
  return { k: duracoes.length - 1, local: frame - (acc - duracoes[duracoes.length - 1]) };
};
