import React from "react";
import { Easing, interpolate, Series, useCurrentFrame } from "remotion";
import { Cabecalho, CenaNumeros, CenaTitulo, entrada, Fundo, passoAtual } from "./comum/Cenas";
import { FitaDeTokens } from "./comum/FitaDeTokens";
import { COR, FPS, MONO, TOKENS } from "./comum/tema";

/**
 * Passos REAIS do rastro do descendente preditivo no exemplo 07
 * (docs/saidas/av2_demo_valido.txt), resumidos para caber no video.
 * pos = posicao do proximo token (lookahead) DEPOIS do passo.
 */
type Passo = {
  pos: number;
  pilha: string[];
  funcao: string;
  olha: string;
  regra: string;
  motivo: string;
  tipo: "first" | "follow" | "consome" | "aceita";
};

const PASSOS: Passo[] = [
  { pos: 3, pilha: ["programa"], funcao: "programa()", olha: "programa", regra: '(0) programa → "programa" ID ";" decls funcoes', motivo: 'consome  programa  Demo  ;', tipo: "first" },
  { pos: 3, pilha: ["programa", "decls"], funcao: "decls()", olha: "funcao", regra: "(2) decls → ε", motivo: '"funcao" está no FOLLOW(decls): não há declarações globais', tipo: "follow" },
  { pos: 3, pilha: ["programa", "funcoes"], funcao: "funcoes()", olha: "funcao", regra: "(3) funcoes → funcao funcoes", motivo: '"funcao" está no FIRST(funcao)', tipo: "first" },
  { pos: 9, pilha: ["programa", "funcoes", "funcao"], funcao: "funcao()", olha: "funcao", regra: '(16) funcao → "funcao" ID "(" params_opt ")" "->" tipo bloco', motivo: "consome  funcao principal ( ) -> inteiro", tipo: "consome" },
  { pos: 10, pilha: ["programa", "funcoes", "funcao", "bloco"], funcao: "bloco()", olha: "{", regra: '(23) bloco → "{" comandos "}"', motivo: "consome  {", tipo: "first" },
  { pos: 10, pilha: ["programa", "funcoes", "funcao", "bloco", "comandos", "comando"], funcao: "comando()", olha: "se", regra: "(27) comando → condicional", motivo: '"se" está no FIRST(condicional)', tipo: "first" },
  { pos: 12, pilha: ["programa", "funcoes", "funcao", "bloco", "comandos", "comando", "condicional"], funcao: "condicional()", olha: "se", regra: '(44) condicional → "se" "(" expressao ")" bloco senao_opt', motivo: "consome  se (", tipo: "consome" },
  { pos: 15, pilha: ["…", "condicional", "expressao", "ou_logico", "…", "primario"], funcao: "expressao()", olha: "x", regra: "desce 1 função por nível de precedência", motivo: "reconhece  x > 0  (op_rel escolhe \">\")", tipo: "consome" },
  { pos: 17, pilha: ["…", "condicional", "bloco"], funcao: "bloco()", olha: "{", regra: '(23) bloco → "{" comandos "}"', motivo: "consome  ) {", tipo: "consome" },
  { pos: 18, pilha: ["…", "bloco", "comandos", "comando"], funcao: "comando()", olha: "mostrar", regra: '(33) comando → ID resto_ident ";"', motivo: "consome  mostrar  — ainda não sabe se é atribuição ou chamada", tipo: "first" },
  { pos: 22, pilha: ["…", "comando", "resto_ident"], funcao: "resto_ident()", olha: "(", regra: '(34) resto_ident → "(" args_opt ")"', motivo: 'o "(" decide: é CHAMADA (graças à fatoração)', tipo: "first" },
  { pos: 23, pilha: ["…", "bloco", "comandos"], funcao: "comandos()", olha: "}", regra: "(25) comandos → ε", motivo: '"}" está no FOLLOW(comandos); consome  }', tipo: "follow" },
  { pos: 23, pilha: ["…", "condicional", "senao_opt"], funcao: "senao_opt()", olha: "}", regra: "(46) senao_opt → ε", motivo: '"}" está no FOLLOW: sem senao, e SEM voltar atrás', tipo: "follow" },
  { pos: 24, pilha: ["programa", "funcoes"], funcao: "funcoes()", olha: "$", regra: "(4) funcoes → ε", motivo: "consome  }  e chega ao fim ($)", tipo: "follow" },
  { pos: 24, pilha: ["programa"], funcao: "programa()", olha: "$", regra: "ACEITA", motivo: "toda a entrada foi consumida, sem nenhum retrocesso", tipo: "aceita" },
];

const DUR = 2.4 * FPS;
const DURACOES = PASSOS.map((_, k) => (k === PASSOS.length - 1 ? 3 * FPS : DUR));
export const DURACAO_EXECUCAO_PREDITIVO = DURACOES.reduce((a, b) => a + b, 0);

const COR_TIPO = { first: COR.amarelo, follow: COR.azul, consome: COR.amarelo, aceita: COR.verde };
const ROTULO_TIPO = { first: "escolhe pelo FIRST", follow: "escolhe ε pelo FOLLOW", consome: "consome tokens", aceita: "resultado" };

export const ExecucaoPreditivo: React.FC = () => {
  const frame = useCurrentFrame();
  const { k, local } = passoAtual(frame, DURACOES);
  const p = PASSOS[k];
  const anterior = k === 0 ? 0 : PASSOS[k - 1].pos;
  const cursor = interpolate(local, [6, 30], [anterior, p.pos], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.45, 0, 0.2, 1),
  });
  const cor = COR_TIPO[p.tipo];

  return (
    <Fundo>
      <Cabecalho rotulo="1 · DESCENDENTE RECURSIVO PREDITIVO" titulo="Uma função por regra, olhando 1 token" />
      <div style={{ position: "absolute", left: 160, top: 250, ...entrada(frame, 6) }}>
        <FitaDeTokens
          tokens={TOKENS}
          cursor={cursor}
          estado={(i) => (p.tipo === "aceita" ? "aceito" : i < cursor - 0.5 ? "consumido" : "normal")}
          corCursor={p.tipo === "aceita" ? COR.verde : COR.amarelo}
          rotuloCursor={p.tipo === "aceita" ? "fim ($)" : "próximo token"}
        />
      </div>

      {/* pilha de chamadas */}
      <div
        style={{
          position: "absolute",
          left: 110,
          top: 480,
          width: 520,
          height: 520,
          borderRadius: 24,
          background: COR.painel,
          border: `2px solid ${COR.linha}`,
          padding: 30,
          boxSizing: "border-box",
          ...entrada(frame, 12),
        }}
      >
        <div style={{ fontSize: 26, color: COR.suave, letterSpacing: 2 }}>PILHA DE CHAMADAS</div>
        <div style={{ display: "flex", flexDirection: "column-reverse", marginTop: 20, gap: 10 }}>
          {p.pilha.map((f, i) => (
            <div
              key={i}
              style={{
                fontFamily: MONO,
                fontSize: 28,
                padding: "8px 18px",
                borderRadius: 10,
                background: i === p.pilha.length - 1 ? "#4A3D17" : COR.fundo,
                border: `2px solid ${i === p.pilha.length - 1 ? COR.amarelo : COR.linha}`,
                marginLeft: Math.min(i, 6) * 14,
              }}
            >
              {f}
              {f === "…" ? "" : "()"}
            </div>
          ))}
        </div>
      </div>

      {/* decisao do passo */}
      <div
        style={{
          position: "absolute",
          left: 690,
          top: 480,
          width: 1120,
          height: 520,
          borderRadius: 24,
          background: COR.painel,
          border: `3px solid ${cor}`,
          padding: "36px 44px",
          boxSizing: "border-box",
          ...entrada(frame, 18),
        }}
      >
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline" }}>
          <div style={{ fontFamily: MONO, fontSize: 52, fontWeight: 700, color: COR.creme }}>
            {"→ "}
            {p.funcao}
          </div>
          <div style={{ fontSize: 26, color: cor, fontWeight: 600 }}>
            passo {k + 1}/{PASSOS.length} · {ROTULO_TIPO[p.tipo]}
          </div>
        </div>
        <div style={{ fontSize: 36, marginTop: 30, color: COR.suave }}>
          olha o próximo token:{" "}
          <span style={{ fontFamily: MONO, color: COR.amarelo, fontWeight: 700 }}>{p.olha}</span>
        </div>
        <div
          style={{
            fontFamily: MONO,
            fontSize: p.tipo === "aceita" ? 96 : 34,
            fontWeight: 700,
            marginTop: 34,
            color: p.tipo === "aceita" ? COR.verde : COR.creme,
            opacity: interpolate(local, [10, 22], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }),
          }}
        >
          {p.tipo === "aceita" ? "✓ " : "⇒ "}
          {p.regra}
        </div>
        <div
          style={{
            fontSize: 34,
            marginTop: 34,
            color: cor,
            opacity: interpolate(local, [22, 34], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }),
          }}
        >
          {p.motivo}
        </div>
      </div>
    </Fundo>
  );
};

export const NumerosPreditivo: React.FC = () => (
  <CenaNumeros
    titulo="Exemplo 07: ACEITA em uma única passada"
    numeros={[
      { valor: "79", rotulo: "funções chamadas" },
      { valor: "24", rotulo: "tokens consumidos" },
      { valor: "0", rotulo: "retrocessos", cor: COR.verde },
    ]}
    rodape="make av2-valido   ·   --so-preditivo   ·   --passos"
  />
);

export const AberturaPreditivo: React.FC = () => (
  <CenaTitulo
    numero="MÉTODO 1 DE 3"
    titulo="Descendente recursivo preditivo"
    ideia="Uma função por não terminal. Olha 1 token. Nunca volta."
    detalhe="A gramática é LL(1): sem recursão à esquerda e fatorada. O FIRST e o FOLLOW dizem qual produção escolher."
  />
);

export const DURACAO_PREDITIVO = 5 * FPS + DURACAO_EXECUCAO_PREDITIVO + 5 * FPS;

export const VideoPreditivo: React.FC = () => (
  <Series>
    <Series.Sequence name="Abertura" durationInFrames={150}>
      <AberturaPreditivo />
    </Series.Sequence>
    <Series.Sequence name="Execução" durationInFrames={DURACAO_EXECUCAO_PREDITIVO}>
      <ExecucaoPreditivo />
    </Series.Sequence>
    <Series.Sequence name="Números" durationInFrames={150}>
      <NumerosPreditivo />
    </Series.Sequence>
  </Series>
);
