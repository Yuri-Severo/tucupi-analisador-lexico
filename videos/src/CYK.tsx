import React from "react";
import { Easing, interpolate, Series, useCurrentFrame } from "remotion";
import { Cabecalho, CenaNumeros, CenaTitulo, entrada, Fundo } from "./comum/Cenas";
import { CELULAS_CYK, COR, FPS, MONO, TOKENS } from "./comum/tema";

const celula = (i: number, j: number) => CELULAS_CYK.find((c) => c.i === i && c.j === j)?.nt ?? [];

const fade = (frame: number, a: number, b: number) =>
  interpolate(frame, [a, b], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });

// ---------------------------------------------------------------------------
// Cena 1: a gramatica vira Forma Normal de Chomsky
// ---------------------------------------------------------------------------

const REGRAS_FNC = [
  ["T_se", "→", '"se"'],
  ["T_abre_par", "→", '"("'],
  ["condicional_1", "→", "T_se  T_abre_par"],
  ["condicional_2", "→", "condicional_1  expressao"],
  ["condicional_3", "→", "condicional_2  T_fecha_par"],
  ["condicional", "→", "condicional_3  bloco"],
];

const ETAPAS = [
  ["GLC", 102],
  ["START", 103],
  ["TERM", 146],
  ["BIN", 211],
  ["DEL", 220],
  ["UNIT", 473],
  ["INÚTEIS", 447],
] as const;

export const CenaFNC: React.FC = () => {
  const frame = useCurrentFrame();
  return (
    <Fundo>
      <Cabecalho rotulo="3 · CYK — PASSO 0" titulo="Primeiro, a gramática vai para a FNC" />
      <div style={{ position: "absolute", left: 110, top: 270, width: 980, ...entrada(frame, 8) }}>
        <div style={{ fontSize: 30, color: COR.suave }}>Só dois formatos de regra são permitidos:</div>
        <div style={{ display: "flex", gap: 30, marginTop: 20 }}>
          <div style={{ fontFamily: MONO, fontSize: 50, padding: "14px 30px", borderRadius: 16, background: COR.painel, border: `2px solid ${COR.amarelo}` }}>A → B C</div>
          <div style={{ fontFamily: MONO, fontSize: 50, padding: "14px 30px", borderRadius: 16, background: COR.painel, border: `2px solid ${COR.amarelo}` }}>A → a</div>
        </div>
        <div style={{ fontSize: 30, color: COR.suave, marginTop: 50, opacity: fade(frame, 40, 55) }}>
          Exemplo real:{" "}
          <span style={{ fontFamily: MONO, color: COR.creme }}>condicional → "se" "(" expressao ")" bloco</span>
        </div>
        <div style={{ marginTop: 22 }}>
          {REGRAS_FNC.map(([a, s, b], k) => (
            <div
              key={k}
              style={{
                fontFamily: MONO,
                fontSize: 32,
                lineHeight: 1.65,
                opacity: fade(frame, 60 + k * 12, 72 + k * 12),
              }}
            >
              <span style={{ color: COR.amarelo, display: "inline-block", width: 290 }}>{a}</span>
              <span style={{ color: COR.suave }}> {s} </span>
              {b}
            </div>
          ))}
        </div>
      </div>
      <div style={{ position: "absolute", left: 1230, top: 270, width: 580, ...entrada(frame, 20) }}>
        <div style={{ fontSize: 30, color: COR.suave, marginBottom: 20 }}>Etapas da conversão (nº de regras)</div>
        {ETAPAS.map(([nome, n], k) => (
          <div key={nome} style={{ display: "flex", alignItems: "center", gap: 18, marginBottom: 16, opacity: fade(frame, 30 + k * 14, 40 + k * 14) }}>
            <div style={{ width: 150, fontFamily: MONO, fontSize: 28, color: COR.creme }}>{nome}</div>
            <div
              style={{
                height: 40,
                borderRadius: 8,
                background: k === ETAPAS.length - 1 ? COR.amarelo : COR.ferrugem,
                width: interpolate(frame, [30 + k * 14, 50 + k * 14], [0, (n / 473) * 300], {
                  extrapolateLeft: "clamp",
                  extrapolateRight: "clamp",
                  easing: Easing.bezier(0.16, 1, 0.3, 1),
                }),
              }}
            />
            <div style={{ fontFamily: MONO, fontSize: 28 }}>{n}</div>
          </div>
        ))}
        <div style={{ fontSize: 26, color: COR.suave, marginTop: 24, lineHeight: 1.4, opacity: fade(frame, 140, 160) }}>
          Sem S0 → ε: a Tucupi não gera a cadeia vazia.
        </div>
      </div>
    </Fundo>
  );
};

// ---------------------------------------------------------------------------
// Cena 2: tabela pequena (tokens 17..21) com os nomes nas celulas
// ---------------------------------------------------------------------------

const PREFERIDOS = ["comandos", "comando", "comando_3", "comando_2", "comando_1", "expressao", "primario_3", "primario_2", "primario_1"];

const nomesCurtos = (nts: string[]) => {
  if (nts.length === 0) return { nomes: [] as string[], resto: 0 };
  const semT = nts.filter((n) => !n.startsWith("T_"));
  const base = semT.length > 0 ? semT : nts;
  const ord = [...base].sort((a, b) => {
    const ia = PREFERIDOS.indexOf(a);
    const ib = PREFERIDOS.indexOf(b);
    return (ia < 0 ? 99 : ia) - (ib < 0 ? 99 : ib);
  });
  return { nomes: ord.slice(0, 2), resto: nts.length - Math.min(2, ord.length) };
};

const I0 = 17;
const N_PEQ = 5;
const POR_COMPRIMENTO = 40; // frames por linha da tabela

export const CenaTabelaPequena: React.FC = () => {
  const frame = useCurrentFrame();
  const W = 300;
  const H = 108;
  const x0 = 200;
  const y0 = 330;
  const tCombo = 30 + N_PEQ * POR_COMPRIMENTO + 20;
  const combo = fade(frame, tCombo, tCombo + 15);
  const destaque = (i: number, j: number) =>
    (i === 17 && j === 21) || (i === 17 && j === 20) || (i === 21 && j === 21);

  return (
    <Fundo>
      <Cabecalho rotulo="3 · CYK — TRECHO  mostrar ( x ) ;" titulo="Cada célula: quem gera aquele trecho" />
      {/* cabecalho com os tokens */}
      {Array.from({ length: N_PEQ }).map((_, c) => (
        <div
          key={c}
          style={{ position: "absolute", left: x0 + c * W, top: y0 - 70, width: W - 12, textAlign: "center", fontFamily: MONO, fontSize: 34, color: COR.amarelo, ...entrada(frame, 6) }}
        >
          {TOKENS[I0 + c]}
          <span style={{ fontSize: 18, color: COR.suave }}> {I0 + c}</span>
        </div>
      ))}
      {Array.from({ length: N_PEQ }).map((_, L) => (
        <div key={L} style={{ position: "absolute", left: x0 - 110, top: y0 + L * H + 34, fontSize: 24, color: COR.suave, opacity: fade(frame, 30 + L * POR_COMPRIMENTO, 40 + L * POR_COMPRIMENTO) }}>
          tam {L + 1}
        </div>
      ))}
      {Array.from({ length: N_PEQ }).flatMap((_, L) =>
        Array.from({ length: N_PEQ - L }).map((__, c) => {
          const i = I0 + c;
          const j = i + L;
          const { nomes, resto } = nomesCurtos(celula(i, j));
          const ini = 30 + L * POR_COMPRIMENTO + c * 6;
          const realce = destaque(i, j) ? combo : 0;
          return (
            <div
              key={`${L}-${c}`}
              style={{
                position: "absolute",
                left: x0 + c * W,
                top: y0 + L * H,
                width: W - 12,
                height: H - 12,
                borderRadius: 12,
                boxSizing: "border-box",
                padding: "8px 12px",
                background: nomes.length ? COR.painel : "transparent",
                border: `${realce > 0.5 ? 4 : 2}px solid ${realce > 0.5 ? (i === 17 && j === 21 ? COR.verde : COR.amarelo) : COR.linha}`,
                opacity: fade(frame, ini, ini + 10),
                fontFamily: MONO,
                fontSize: 22,
                lineHeight: 1.35,
                color: COR.creme,
              }}
            >
              <div style={{ fontSize: 15, color: COR.suave }}>
                T[{i}..{j}]
              </div>
              {nomes.length ? (
                <>
                  {nomes.map((n) => (
                    <div key={n}>{n}</div>
                  ))}
                  {resto > 0 ? <div style={{ position: "absolute", right: 12, bottom: 8, fontSize: 18, color: COR.suave }}>+{resto}</div> : null}
                </>
              ) : (
                <div style={{ color: COR.suave, fontSize: 30, marginTop: 6 }}>∅</div>
              )}
            </div>
          );
        }),
      )}
      <div
        style={{
          position: "absolute",
          left: 1010,
          top: 560,
          width: 800,
          padding: "26px 34px",
          borderRadius: 20,
          background: COR.painel,
          border: `3px solid ${COR.verde}`,
          opacity: combo,
          boxSizing: "border-box",
        }}
      >
        <div style={{ fontWeight: 800, fontSize: 36 }}>Combinação de células</div>
        <div style={{ fontSize: 24, color: COR.suave, marginTop: 4 }}>ponto de divisão k = 20: [17..20] + [21..21]</div>
        <div style={{ fontFamily: MONO, marginTop: 16, fontSize: 27, lineHeight: 1.6 }}>
          <span style={{ color: COR.amarelo }}>comando_3</span> ∈ T[17..20]
          <br />
          <span style={{ color: COR.amarelo }}>T_ponto_virgula</span> ∈ T[21..21]
          <br />
          <span style={{ color: COR.verde }}>comandos → comando_3 T_ponto_virgula</span>
          <br />
          <span style={{ fontWeight: 700 }}>⇒ comandos ∈ T[17..21]</span>
        </div>
      </div>
      <div style={{ position: "absolute", left: 110, top: 880, width: 900, fontSize: 28, color: COR.suave, lineHeight: 1.4, opacity: fade(frame, 30, 45) }}>
        Linha a linha: primeiro os trechos de 1 token, depois 2, 3… Cada trecho maior junta dois menores em cada ponto de divisão k.
      </div>
    </Fundo>
  );
};

// ---------------------------------------------------------------------------
// Cena 3: a tabela inteira (24 tokens) e a raiz
// ---------------------------------------------------------------------------

export const CenaTabelaGrande: React.FC = () => {
  const frame = useCurrentFrame();
  const n = TOKENS.length;
  const W = 64;
  const H = 25;
  const x0 = 190;
  const y0 = 300;
  const porComp = 6;
  const tRaiz = 20 + n * porComp + 10;
  const raiz = fade(frame, tRaiz, tRaiz + 15);
  const marcado = (i: number, j: number) => (i === 0 && j === 23) || (i === 0 && j === 2) || (i === 3 && j === 23);

  return (
    <Fundo>
      <Cabecalho rotulo="3 · CYK — A ENTRADA INTEIRA (24 TOKENS)" titulo="Aceita se S0 está no topo" />
      {TOKENS.map((t, c) => (
        <div key={c} style={{ position: "absolute", left: x0 + c * W, top: y0 - 40, width: W - 4, textAlign: "center", fontFamily: MONO, fontSize: 16, color: COR.amarelo, overflow: "hidden", ...entrada(frame, 4) }}>
          {t.slice(0, 4)}
        </div>
      ))}
      {Array.from({ length: n }).flatMap((_, L) =>
        Array.from({ length: n - L }).map((__, c) => {
          const nts = celula(c, c + L);
          const ini = 20 + L * porComp;
          const m = marcado(c, c + L) ? raiz : 0;
          return (
            <div
              key={`${L}-${c}`}
              style={{
                position: "absolute",
                left: x0 + c * W,
                top: y0 + L * H,
                width: W - 4,
                height: H - 4,
                borderRadius: 4,
                background: nts.length ? (m > 0.5 ? (c === 0 && L === 23 ? COR.verde : COR.amarelo) : "#2B4A3E") : "#18261F",
                color: m > 0.5 ? COR.fundo : COR.creme,
                fontFamily: MONO,
                fontSize: 14,
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                opacity: fade(frame, ini, ini + 6),
              }}
            >
              {c === 0 && L === 23 ? "S0" : nts.length || ""}
            </div>
          );
        }),
      )}
      <div
        style={{
          position: "absolute",
          left: 1000,
          top: 580,
          width: 820,
          padding: "26px 34px",
          borderRadius: 20,
          background: COR.painel,
          border: `3px solid ${COR.verde}`,
          opacity: raiz,
          fontSize: 30,
          lineHeight: 1.5,
        }}
      >
        <div style={{ fontWeight: 800, fontSize: 38 }}>Raiz: k = 2</div>
        <div style={{ fontFamily: MONO, marginTop: 8, fontSize: 27 }}>
          <span style={{ color: COR.amarelo }}>programa_3</span> ∈ T[0..2] "programa Demo ;"
          <br />
          <span style={{ color: COR.amarelo }}>funcoes</span> ∈ T[3..23] "funcao … {'}'}"
          <br />
          regra <span style={{ color: COR.verde }}>S0 → programa_3 funcoes</span>
          <br />
          <span style={{ color: COR.verde, fontWeight: 700, fontSize: 40 }}>S0 ∈ T[0..23] ⇒ ACEITA</span>
        </div>
      </div>
      <div style={{ position: "absolute", left: 110, top: 940, fontSize: 26, color: COR.suave, opacity: fade(frame, 20, 30) }}>
        número = quantos não terminais geram o trecho · linha = tamanho do trecho · coluna = posição inicial
      </div>
    </Fundo>
  );
};

export const AberturaCYK: React.FC = () => (
  <CenaTitulo
    numero="MÉTODO 3 DE 3"
    titulo="CYK (Cocke-Younger-Kasami)"
    ideia="De baixo para cima: monta a tabela de todos os trechos."
    detalhe="Usa a gramática na Forma Normal de Chomsky. Não escolhe produções: calcula todas as possibilidades de uma vez."
  />
);

export const NumerosCYK: React.FC = () => (
  <CenaNumeros
    titulo="Exemplo 07: S0 no topo da tabela ⇒ ACEITA"
    numeros={[
      { valor: "447", rotulo: "regras na FNC" },
      { valor: "55", rotulo: "células não vazias" },
      { valor: "2300", rotulo: "combinações testadas" },
    ]}
    rodape="make av2-valido   ·   --so-cyk   ·   --celula 17 21"
  />
);

export const DURACAO_FNC = 7 * FPS;
export const DURACAO_TAB_PEQ = 30 + N_PEQ * POR_COMPRIMENTO + 20 + 5 * FPS;
export const DURACAO_TAB_GRANDE = 20 + 24 * 6 + 10 + 5 * FPS;
export const DURACAO_CYK = 5 * FPS + DURACAO_FNC + DURACAO_TAB_PEQ + DURACAO_TAB_GRANDE + 5 * FPS;

export const VideoCYK: React.FC = () => (
  <Series>
    <Series.Sequence name="Abertura" durationInFrames={150}>
      <AberturaCYK />
    </Series.Sequence>
    <Series.Sequence name="FNC" durationInFrames={DURACAO_FNC}>
      <CenaFNC />
    </Series.Sequence>
    <Series.Sequence name="Tabela pequena" durationInFrames={DURACAO_TAB_PEQ}>
      <CenaTabelaPequena />
    </Series.Sequence>
    <Series.Sequence name="Tabela inteira" durationInFrames={DURACAO_TAB_GRANDE}>
      <CenaTabelaGrande />
    </Series.Sequence>
    <Series.Sequence name="Números" durationInFrames={150}>
      <NumerosCYK />
    </Series.Sequence>
  </Series>
);
