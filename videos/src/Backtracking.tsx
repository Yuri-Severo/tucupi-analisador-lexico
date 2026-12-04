import React from "react";
import { Easing, interpolate, Series, useCurrentFrame } from "remotion";
import { Cabecalho, CenaNumeros, CenaTitulo, entrada, Fundo, passoAtual } from "./comum/Cenas";
import { EstadoToken, FitaDeTokens } from "./comum/FitaDeTokens";
import { COR, FPS, MONO, SERIE_BACKTRACKING, TOKENS } from "./comum/tema";

type Tipo = "consome" | "salva" | "tenta" | "falha" | "volta" | "cascata" | "aceita";

/**
 * Passos REAIS do backtracking no exemplo 07 (AnalisadorBacktracking.eventos()):
 * os dois retrocessos que a demonstracao pede, mais a cascata da etapa posterior.
 */
type Passo = {
  de: number;
  ate: number;
  tipo: Tipo;
  titulo: string;
  detalhe: string;
  consumidos: number; // tokens ja aceitos em definitivo (antes da tentativa)
  tentativa?: [number, number];
  devolvido?: [number, number];
  erro?: number;
  pinos: number[];
};

const PASSOS: Passo[] = [
  { de: 0, ate: 10, tipo: "consome", titulo: "Começo sem dúvidas", detalhe: "programa … { : só uma alternativa serve em cada ponto", consumidos: 0, tentativa: [0, 10], pinos: [] },
  { de: 10, ate: 10, tipo: "salva", titulo: "◆ Ponto de escolha: condicional", detalhe: "2 alternativas começam com \"se\". SALVA a posição 10.", consumidos: 10, pinos: [10] },
  { de: 10, ate: 17, tipo: "tenta", titulo: "→ Tenta 1/2: se ( … ) bloco senao …", detalhe: "consome  se ( x > 0 ) {", consumidos: 10, tentativa: [10, 17], pinos: [10] },
  { de: 17, ate: 18, tipo: "tenta", titulo: "◆ comando: tenta a ATRIBUIÇÃO", detalhe: "SALVA a posição 17 e consome  mostrar", consumidos: 10, tentativa: [10, 18], pinos: [10, 17] },
  { de: 18, ate: 18, tipo: "falha", titulo: "✘ Falhou na posição 18", detalhe: 'esperava "=" (ou +=, -=, …) mas veio "("', consumidos: 10, tentativa: [10, 18], erro: 18, pinos: [10, 17] },
  { de: 18, ate: 17, tipo: "volta", titulo: "↩ Volta para a posição 17", detalhe: "devolve  mostrar  e tenta a próxima alternativa", consumidos: 10, tentativa: [10, 17], devolvido: [17, 18], pinos: [10, 17] },
  { de: 17, ate: 23, tipo: "tenta", titulo: "→ Tenta a CHAMADA: ID ( args ) ;", detalhe: "consome  mostrar ( x ) ;  }   ✓ deu certo", consumidos: 10, tentativa: [10, 23], pinos: [10] },
  { de: 23, ate: 23, tipo: "falha", titulo: "✘ Falha numa ETAPA POSTERIOR", detalhe: 'o bloco do se terminou; esperava "senao" mas veio "}"', consumidos: 10, tentativa: [10, 23], erro: 23, pinos: [10] },
  { de: 23, ate: 23, tipo: "cascata", titulo: "Reabre 7 pontos de escolha internos", detalhe: "primario @19 · args_opt @19 · comandos @17 · primario @14 · op_rel @13 · resto_rel @13 · primario @12 → nenhum resolve", consumidos: 10, tentativa: [10, 23], erro: 23, pinos: [10, 12, 13, 14, 17, 19] },
  { de: 23, ate: 10, tipo: "volta", titulo: "↩ Volta para a posição 10", detalhe: "devolve os 13 tokens da tentativa 1", consumidos: 10, devolvido: [10, 23], pinos: [10] },
  { de: 10, ate: 23, tipo: "tenta", titulo: "→ Tenta 2/2: se ( … ) bloco  (sem senao)", detalhe: "relê os mesmos 13 tokens   ✓ deu certo", consumidos: 10, tentativa: [10, 23], pinos: [10] },
  { de: 23, ate: 24, tipo: "aceita", titulo: "✓ ACEITA", detalhe: "consome a última  }  e chega ao fim ($)", consumidos: 24, pinos: [] },
];

const DURACOES = PASSOS.map((p) => (p.tipo === "cascata" ? 4 * FPS : p.tipo === "aceita" ? 3 * FPS : 2.6 * FPS));
export const DURACAO_EXECUCAO_BT = DURACOES.reduce((a, b) => a + b, 0);

const COR_TIPO: Record<Tipo, string> = {
  consome: COR.verde,
  salva: COR.azul,
  tenta: COR.amarelo,
  falha: COR.vermelho,
  volta: COR.ferrugem,
  cascata: COR.ferrugem,
  aceita: COR.verde,
};

export const ExecucaoBacktracking: React.FC = () => {
  const frame = useCurrentFrame();
  const { k, local } = passoAtual(frame, DURACOES);
  const p = PASSOS[k];
  const cursor = interpolate(local, [6, p.tipo === "volta" ? 26 : 36], [p.de, p.ate], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.45, 0, 0.2, 1),
  });
  const cor = COR_TIPO[p.tipo];

  const estado = (i: number): EstadoToken => {
    if (p.tipo === "aceita") return "aceito";
    if (p.erro === i) return "erro";
    if (p.devolvido && i >= p.devolvido[0] && i < p.devolvido[1]) return "devolvido";
    if (i < p.consumidos) return "consumido";
    if (p.tentativa && i >= p.tentativa[0] && i < Math.min(p.tentativa[1], cursor + 0.5)) {
      return p.tipo === "consome" ? "consumido" : "tentativa";
    }
    return "normal";
  };

  return (
    <Fundo>
      <Cabecalho rotulo="2 · DESCENDENTE COM BACKTRACKING" titulo="Salva a posição, tenta, e volta se falhar" />
      <div style={{ position: "absolute", left: 160, top: 250, ...entrada(frame, 6) }}>
        <FitaDeTokens
          tokens={TOKENS}
          cursor={cursor}
          estado={estado}
          corCursor={cor}
          marcas={p.pinos.map((pos) => ({
            pos,
            texto: pos === 10 || pos === 17 ? `◆ salvo @${pos}` : "",
            cor: pos === 10 || pos === 17 ? COR.azul : COR.ferrugem,
          }))}
        />
      </div>

      <div
        style={{
          position: "absolute",
          left: 110,
          right: 110,
          top: 500,
          height: 330,
          borderRadius: 24,
          background: COR.painel,
          border: `3px solid ${cor}`,
          padding: "40px 50px",
          boxSizing: "border-box",
          ...entrada(frame, 14),
        }}
      >
        <div style={{ fontSize: 26, color: cor, fontWeight: 600, letterSpacing: 2 }}>
          PASSO {k + 1}/{PASSOS.length}
        </div>
        <div
          style={{
            fontSize: p.tipo === "aceita" ? 96 : 60,
            fontWeight: 800,
            marginTop: 14,
            color: p.tipo === "aceita" ? COR.verde : p.tipo === "falha" ? COR.vermelho : COR.creme,
            scale: interpolate(local, [0, 10], [0.96, 1], {
              extrapolateLeft: "clamp",
              extrapolateRight: "clamp",
              easing: Easing.spring({ damping: 12 }),
              output: "perceptual-scale",
            }),
          }}
        >
          {p.titulo}
        </div>
        <div
          style={{
            fontFamily: MONO,
            fontSize: 34,
            marginTop: 26,
            color: COR.suave,
            opacity: interpolate(local, [12, 24], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }),
          }}
        >
          {p.detalhe}
        </div>
      </div>

      <div style={{ position: "absolute", left: 110, top: 880, display: "flex", gap: 36, fontSize: 28, color: COR.suave, ...entrada(frame, 20) }}>
        <Legenda cor={COR.verde} texto="aceito" />
        <Legenda cor={COR.amarelo} texto="consumido na tentativa" />
        <Legenda cor={COR.vermelho} texto="onde falhou" />
        <Legenda cor={COR.ferrugem} texto="devolvido (retrocesso)" />
        <Legenda cor={COR.azul} texto="posição salva" />
      </div>
    </Fundo>
  );
};

const Legenda: React.FC<{ cor: string; texto: string }> = ({ cor, texto }) => (
  <div style={{ display: "flex", alignItems: "center", gap: 12 }}>
    <div style={{ width: 26, height: 26, borderRadius: 6, border: `3px solid ${cor}` }} />
    {texto}
  </div>
);

/** Grafico "posicao na entrada x evento", a partir da serie REAL do rastro. */
export const GraficoBacktracking: React.FC = () => {
  const frame = useCurrentFrame();
  const serie: [number, string][] = [[0, "c"], ...SERIE_BACKTRACKING];
  const L = 1600;
  const A = 560;
  const x = (i: number) => (i / (serie.length - 1)) * L;
  const y = (pos: number) => A - (pos / 24) * A;
  const visiveis = interpolate(frame, [20, 20 + 6 * FPS], [1, serie.length], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const n = Math.floor(visiveis);
  const pontos = serie.slice(0, n).map(([pos], i) => `${i === 0 ? "M" : "L"} ${x(i)} ${y(pos)}`).join(" ");
  // maior queda: 23 -> 10
  let iQueda = 1;
  for (let i = 1; i < serie.length; i++) {
    if (serie[i - 1][0] - serie[i][0] > serie[iQueda - 1][0] - serie[iQueda][0]) iQueda = i;
  }
  // fundo da cascata: menor posicao depois do pico
  let iVale = iQueda;
  for (let i = iQueda; i < serie.length && serie[i][1] === "v"; i++) {
    if (serie[i][0] <= serie[iVale][0]) iVale = i;
  }
  for (let i = iQueda; i < serie.length; i++) {
    if (serie[i][0] < serie[iVale][0]) iVale = i;
    if (serie[i][0] > serie[iQueda - 1][0] - 4 && i > iQueda + 2) break;
  }

  return (
    <Fundo>
      <Cabecalho rotulo="2 · DESCENDENTE COM BACKTRACKING" titulo="O retrocesso visto como gráfico" />
      <div style={{ position: "absolute", left: 200, top: 290, ...entrada(frame, 6) }}>
        <svg width={L + 40} height={A + 60} style={{ overflow: "visible" }}>
          {[0, 6, 12, 18, 24].map((v) => (
            <g key={v}>
              <line x1={0} x2={L} y1={y(v)} y2={y(v)} stroke={COR.linha} strokeWidth={2} />
              <text x={-20} y={y(v) + 8} fill={COR.suave} fontSize={24} textAnchor="end" fontFamily={MONO}>
                {v}
              </text>
            </g>
          ))}
          <path d={pontos} fill="none" stroke={COR.amarelo} strokeWidth={5} strokeLinejoin="round" />
          {serie.slice(0, n).map(([pos, ev], i) =>
            ev === "v" ? <circle key={i} cx={x(i)} cy={y(pos)} r={9} fill={COR.vermelho} /> : null,
          )}
          {n > iVale ? (
            <g>
              <line x1={x(iQueda - 1)} x2={x(iQueda - 1)} y1={y(serie[iQueda - 1][0])} y2={y(serie[iVale][0]) + 50} stroke={COR.ferrugem} strokeWidth={3} strokeDasharray="8 8" />
              <line x1={x(iQueda - 1)} x2={x(iVale)} y1={y(serie[iVale][0]) + 50} y2={y(serie[iVale][0]) + 50} stroke={COR.ferrugem} strokeWidth={3} />
              <text x={(x(iQueda - 1) + x(iVale)) / 2} y={y(serie[iVale][0]) + 100} fill={COR.creme} fontSize={30} fontFamily={MONO} textAnchor="middle">
                cascata: 23 → 10, devolve 13 tokens
              </text>
            </g>
          ) : null}
        </svg>
        <div style={{ position: "absolute", left: -250, top: 260, rotate: "-90deg", fontSize: 26, color: COR.suave }}>
          posição na entrada
        </div>
        <div style={{ marginTop: 20, fontSize: 26, color: COR.suave, textAlign: "center", width: L }}>
          eventos do rastro real (consumir um token sobe · retroceder despenca)  ·  ● = retrocesso
        </div>
      </div>
    </Fundo>
  );
};

export const AberturaBacktracking: React.FC = () => (
  <CenaTitulo
    numero="MÉTODO 2 DE 3"
    titulo="Descendente com backtracking"
    ideia="Tentativa e erro: salva a posição, tenta, volta."
    detalhe="Gramática sem fatoração: alternativas com o mesmo começo (atribuição × chamada, se com/sem senao)."
  />
);

export const NumerosBacktracking: React.FC = () => (
  <CenaNumeros
    titulo="Exemplo 07: ACEITA depois de voltar atrás"
    numeros={[
      { valor: "14", rotulo: "retrocessos", cor: COR.ferrugem },
      { valor: "73", rotulo: "tokens relidos" },
      { valor: "479", rotulo: "alternativas tentadas" },
    ]}
    rodape="make av2-valido   ·   --so-backtracking   ·   --passos"
  />
);

export const DURACAO_GRAFICO_BT = 9 * FPS;
export const DURACAO_BACKTRACKING = 5 * FPS + DURACAO_EXECUCAO_BT + DURACAO_GRAFICO_BT + 5 * FPS;

export const VideoBacktracking: React.FC = () => (
  <Series>
    <Series.Sequence name="Abertura" durationInFrames={150}>
      <AberturaBacktracking />
    </Series.Sequence>
    <Series.Sequence name="Execução" durationInFrames={DURACAO_EXECUCAO_BT}>
      <ExecucaoBacktracking />
    </Series.Sequence>
    <Series.Sequence name="Gráfico" durationInFrames={DURACAO_GRAFICO_BT}>
      <GraficoBacktracking />
    </Series.Sequence>
    <Series.Sequence name="Números" durationInFrames={150}>
      <NumerosBacktracking />
    </Series.Sequence>
  </Series>
);
