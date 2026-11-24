# Tucupi — Analisadores sintáticos LL(1) e SLR(1)

Este documento descreve a parte **tabelada** do trabalho: a transformação da
gramática até LL(1), o analisador LL(1) (FIRST, FOLLOW, tabela e pilha com
MATCH) e o analisador SLR(1) (itens LR(0), tabela ACTION/GOTO e pilha de
deslocamento/redução). Tudo é implementado à mão em Java; o único uso de
ferramenta é o JFlex, no analisador léxico, como permite o enunciado.

Os números deste documento vêm da saída real do programa
([`saidas/ll1_slr_relatorio.txt`](saidas/ll1_slr_relatorio.txt)).

---

## 1. Como rodar

```bash
make analisadores                 # imprime TODO o relatório (gramáticas, FIRST/FOLLOW, tabelas)
make testes                       # 38 verificações, sem dependências externas
java -cp out br.edu.cesupa.tucupi.MainAnalisadores exemplos/06_requisitos_minimos.tcp
java -cp out br.edu.cesupa.tucupi.MainAnalisadores --resumo --so-slr arquivo.tcp
./build.sh                        # compila, testa e roda a demonstração (sem make)
```

Códigos de saída: `0` aceito · `1` rejeitado · `2` uso incorreto.

---

## 2. Transformação da gramática (ordem exigida pelo enunciado)

O enunciado pede, nesta ordem: **(a)** eliminar ambiguidade, **(b)** incluir
associatividade e precedência, **(c)** eliminar recursão à esquerda e
**(d)** fatorar. Cada passo está abaixo com o exemplo da própria linguagem.

### 2.1 (a) Eliminação de ambiguidade

Uma gramática ingênua para expressões:

```
E -> E "+" E | E "-" E | E "*" E | E "/" E | E "**" E | "-" E | "(" E ")" | IDENTIFICADOR | LIT_INTEIRO
```

É **ambígua**: a frase `1 - 2 - 3` tem duas árvores (`(1-2)-3` e `1-(2-3)`), e
`1 + 2 * 3` também (`(1+2)*3` e `1+(2*3)`). Um compilador precisa de **uma**
resposta. A ambiguidade some quando se decide, para cada operador, quem tem
prioridade e como associa (passo b).

Também há ambiguidade clássica do `se` sem chaves (*senão pendente*):
`se (a) se (b) x = 1; senao x = 2;` — o `senao` pertence ao `se` interno ou ao
externo? A linguagem evita isso por construção: o corpo de `se` é **sempre** um
`bloco` entre chaves (`bloco = "{" comandos "}"`), então cada `senao` tem um
único dono.

### 2.2 (b) Precedência e associatividade

Um **nível de gramática por precedência**, do menos para o mais prioritário:

| Nível (não-terminal) | Operadores | Associatividade |
|---|---|---|
| `ou_logico` | `\|\|` | esquerda |
| `e_logico` | `&&` | esquerda |
| `igualdade` | `==` `!=` | esquerda |
| `relacional` | `<` `<=` `>` `>=` | esquerda |
| `deslocamento` | `<<` `>>` | esquerda |
| `soma` | `+` `-` (binários) | esquerda |
| `produto` | `*` `/` `%` | esquerda |
| `unario` | `!` `+` `-` (unários) | — (prefixo) |
| `potencia` | `**` | **direita** |
| `posfixo` | `[índice]` `.campo` | — |
| `primario` | literal, `nulo`, identificador, chamada, `( expressao )` | — |

Por que essa ordem:

- Quanto **mais fundo** o nível, **mais cedo** o operador é agrupado. Logo
  `1 + 2 * 3` vira `1 + (2 * 3)`, porque `*` está num nível mais fundo que `+`.
- `**` associa à **direita**: `2 ** 3 ** 2 = 2 ** (3 ** 2)`. Por isso a regra
  `potencia -> posfixo "**" unario` chama `unario` (e não `potencia`) do lado
  direito: a recursão fica à direita.
- `unario` fica **acima** de `potencia`: `-2 ** 2 = -(2 ** 2) = -4`.

A mesma precedência é conferida no teste de árvore da etapa 2
([`testes/sintatico/validos/02_precedencia.arvore`](../testes/sintatico/validos/02_precedencia.arvore)).

### 2.3 (c) Eliminação da recursão à esquerda

A regra `A -> A α | β` (recursão à esquerda, que faz o LL(1) entrar em laço)
vira:

```
A  -> β A'
A' -> α A' | ε
```

Aplicado ao nível `soma`:

```
antes:   soma -> soma "+" produto | soma "-" produto | produto     (recursão à esquerda)
depois:  soma      -> produto resto_soma
         resto_soma -> op_soma produto resto_soma | eps
         op_soma    -> "+" | "-"
```

O mesmo para `ou_logico`, `e_logico`, `igualdade`, `relacional`, `deslocamento`,
`produto` e `expressao` (todos com a mesma forma).

Consequência: a árvore continua **associando à esquerda** (`a - b - c` =
`(a - b) - c`), porque o laço `resto_soma` é processado na ordem da entrada.
Conferido à mão na árvore do LL(1) e do SLR(1) para `1 + 2 * 3 - 4`: os dois dão
`(1 + (2 * 3)) - 4`.

### 2.4 (d) Fatoração

Quando duas alternativas começam com o mesmo prefixo, o LL(1) não consegue
escolher com 1 token de lookahead. Exemplos reais da Tucupi:

**Atribuição × chamada.** Ambas começam com `IDENTIFICADOR`:

```
antes:  comando -> IDENTIFICADOR "(" args_opt ")"          (chamada)
                 | IDENTIFICADOR sufixos op_atribuicao expressao   (atribuição)
depois: comando    -> IDENTIFICADOR resto_ident
        resto_ident -> "(" args_opt ")" | sufixos op_atribuicao expressao
```

O token **seguinte** ao identificador decide: `(` é chamada; `=`, `+=`, `[` ou `.`
é atribuição.

**Identificador em expressão.** `primario -> IDENTIFICADOR | IDENTIFICADOR "(" ... ")"`
vira `primario -> IDENTIFICADOR chamada_opt` com `chamada_opt -> "(" args_opt ")" | eps`.

**Opcionais.** `senao` (`senao_opt`), `passo` (`passo_opt`), `;` de `retorne`
(`expr_opt`) e a lista de parâmetros (`params_opt`) seguem o mesmo padrão: um
não-terminal com a alternativa `eps`.

### 2.5 Resultado: a gramática LL(1) final

A gramática final está em [`src/main/java/br/edu/cesupa/tucupi/gramatica/GramaticasTucupi.java`](../src/main/java/br/edu/cesupa/tucupi/gramatica/GramaticasTucupi.java)
(campo `LL1`). Tem **124 produções**. A gramática EBNF de referência
continua em [`gramatica.ebnf`](gramatica.ebnf).

### 2.6 Gramática para o SLR(1)

O analisador SLR(1) é **ascendente**, e a pilha de deslocamento/redução aceita
**recursão à esquerda** sem problema. Por isso a mesma linguagem é reescrita de
forma mais direta (campo `SLR1`, **102 produções**): listas com
`lista -> lista item | eps` e níveis de expressão com `expressao -> expressao "||" e_logico | e_logico`.

Essa reescrita não muda a linguagem: os casos de teste e os exemplos têm **o
mesmo veredito** nos três analisadores (ver seção 6).

---

## 3. Analisador LL(1)

Código: pacote `br.edu.cesupa.tucupi.gramatica` (conjuntos) e
`br.edu.cesupa.tucupi.ll1` (tabela e analisador). Segue a ordem exigida:

### 3.1 Conjuntos FIRST e FOLLOW

Calculados por **ponto fixo** (repete até não mudar mais), em
`ConjuntosFirstFollow`. Exemplos (saída real):

```
FIRST(comando)  = { "var", "constante", IDENTIFICADOR, "se", "enquanto", "para", "leia", "escreva", "retorne" }
FOLLOW(comando) = { "var", "constante", IDENTIFICADOR, "se", "enquanto", "para", "leia", "escreva", "retorne", "}" }
FIRST(primario) = { LIT_INTEIRO, LIT_REAL, LIT_TEXTO, LIT_CARACTERE, LIT_LOGICO, "nulo", IDENTIFICADOR, "(" }
FOLLOW(decls)   = { "funcao", $ }
```

Validado com o **exemplo clássico do livro-texto** (`E -> T E'`, …), cujos
conjuntos são conhecidos: `FIRST(E) = {(, id}`, `FOLLOW(E) = {), $}`,
`FOLLOW(T) = {+, ), $}`, `FOLLOW(F) = {*, +, ), $}` — primeira seção de
`TestesLL1SLR`.

### 3.2 Tabela de análise LL(1)

`M[A, a]` (`TabelaLL1`): para cada produção `A -> α`:

1. para cada terminal `a` em FIRST(α): `M[A, a] = A -> α`;
2. se α é anulável: para cada `b` em FOLLOW(A): `M[A, b] = A -> α`.

Se uma casela recebe **duas** produções, a gramática **não é LL(1)**. A tabela da
Tucupi tem **450 caselas preenchidas** e **0 conflitos**. Os conflitos são
detectados de verdade: o teste da recursão à esquerda (`E -> E + T | T`) é
rejeitado como não-LL(1).

### 3.3 Pilha com MATCH (`AnalisadorLL1`)

```
pilha := [ programa ]
enquanto a pilha não estiver vazia:
    X := topo;  a := token atual
    se X é terminal:   se X == a: desempilha, consome (MATCH)   senão: ERRO
    se X é não-terminal:  se M[X, a] existe: desempilha X, empilha o corpo ao contrário
                          senão: ERRO (casela vazia)
aceita se o token atual for EOF ($)
```

Cada expansão é registrada, o que dá a **derivação mais à esquerda** (289
produções no `02_precedencia.tcp` e 894 no `06_requisitos_minimos.tcp`; o SLR(1)
faz 175 e 520 reduções nesses mesmos arquivos).

---

## 4. Analisador SLR(1)

Código: pacote `br.edu.cesupa.tucupi.slr`.

### 4.1 Coleção canônica de itens LR(0)

- **Item**: produção com um ponto (`Item`), ex.: `soma -> soma . "+" produto`.
- **Aumento**: `programa' -> programa` é a produção 0.
- **Fechamento** (`ColecaoLR0.fechamento`): se o ponto precede um não-terminal
  `B`, inclui `B -> . γ` para cada produção de `B`.
- **goto(I, X)**: avança o ponto sobre `X` em todos os itens de `I` e fecha.
- A coleção é gerada a partir do estado 0 até não surgir estado novo.

Para a Tucupi: **184 estados** (`I0` … `I183`).

### 4.2 Tabela SLR(1)

`TabelaSLR1`:

- `goto(Ii, a) = Ij` com `a` terminal  →  **deslocar** `j`;
- item completo `A -> α .`  →  **reduzir** pela produção para cada `a` em **FOLLOW(A)**;
- `programa' -> programa .` com `$`  →  **aceitar**;
- `goto(Ii, A) = Ij` com `A` não-terminal  →  **desvio** `j` (GOTO).

Usar **FOLLOW** (e não o lookahead exato do LR(1)) é o que torna essa tabela SLR. Se uma
casela recebe duas ações (deslocar × reduzir, ou reduzir × reduzir), a gramática
**não é SLR(1)**. Para a Tucupi: **1734 ações** e **314 desvios**, com **0 conflitos**.
O teste com a gramática ambígua `E -> E + E | id` é rejeitado como não-SLR(1)
(conflito deslocar × reduzir), conforme esperado.

### 4.3 Algoritmo de análise (`AnalisadorSLR1`)

```
pilha de estados := [0];  a := token atual
repita:
    ação := ACTION[topo, a]
    deslocar j:  empilha o token e j; consome a
    reduzir A -> β:  desempilha |β| estados e |β| nós (viram filhos de A);
                     empilha GOTO[topo, A]; registra a produção
    aceitar:     fim
    vazia:       ERRO (com os terminais esperados naquele estado)
```

---

## 5. Diferença entre os analisadores e o que cada um entrega

| | Descida recursiva (etapa 2) | LL(1) tabelado | SLR(1) tabelado |
|---|---|---|---|
| Decisão | código de cada método | tabela `M[A, a]` | tabela ACTION/GOTO |
| Pilha | pilha de chamadas Java | pilha explícita de símbolos | pilha explícita de estados |
| Saída | árvore **abstrata** (AST, sem `eps`) | árvore de **derivação** (com nós de não-terminais) | árvore de **derivação** |
| Mensagem de erro | rótulo + caminho de produções | casela vazia da tabela | estado LR(0) e terminais esperados |

A árvore de derivação mostra os não-terminais da gramática (`decl_valor`,
`resto_soma`…), por isso é maior que a AST. Ela é o que a teoria descreve.

---

## 6. Testes e validação

`make testes` roda `TestesSintaticos` (19 casos) e `TestesLL1SLR` (38 casos):

1. **Livro-texto** (11 casos): FIRST/FOLLOW conferidos; recursão à esquerda e
   ambiguidade **detectadas** como conflito; `x + y * (z + w)` aceita e `x + * y`
   rejeitada em `1:5` pelo SLR(1).
2. **Gramáticas da Tucupi** (2 casos): LL(1) com 0 conflitos; SLR(1) com 0 conflitos.
3. **Válidos** (9): aceitos pelo LL(1) **e** pelo SLR(1).
4. **Inválidos** (10): rejeitados **na mesma posição** do comentário
   `// espera-erro: L:C` pelos dois.
5. **Exemplos** (6): mesmo veredito nos **três** analisadores (descida recursiva,
   LL(1), SLR(1)), inclusive o `02_erros.tcp`, que contém erros léxicos.

Os resultados ficam em [`saidas/testes_ll1_slr.txt`](saidas/testes_ll1_slr.txt).

---

## 7. Exemplo que cobre o mínimo exigido

[`exemplos/06_requisitos_minimos.tcp`](../exemplos/06_requisitos_minimos.tcp)
tem, numa única unidade de compilação:

| Exigência do enunciado | Onde está no exemplo |
|---|---|
| declaração de variáveis (int, float, double) | `var a : inteiro`, `var taxa : real`, `var rotulo : texto` |
| bloco principal | `funcao principal() -> inteiro` |
| blocos condicionais if/else | `se … senao se … senao` |
| equações matemáticas | `(a + 3) * taxa - 2 ** 3 / 4`, `b = dobro(a) + 1` |
| regras lógicas | `!(a > LIMITE) && (a != 0 \|\| b == 1)` |

Além disso usa `constante`, `funcao` com parâmetro, `enquanto`, `para … passo`,
`escreva` e atribuições compostas.

---

## 8. O que ficou de fora, e por quê

- **Conversor automático de gramática (LL(1) para equipes de 5 a 6 pessoas).**
  Não se aplica: a equipe tem 4 integrantes. A transformação foi feita à mão e
  documentada na seção 2.
- **Entrega no Google Classroom e publicação no GitHub.** Não foram feitas. São
  ações externas que dependem de decisão da equipe.
- **Apresentação de 15 minutos e artigo** (`docs/artigo/`). Não foram alterados.
  O artigo ainda descreve só a etapa 2 (descida recursiva).
- **Análise semântica, geração de código e recuperação de erros** (continuar após
  o primeiro erro). Fora do escopo do enunciado.
- **Analisador de descida recursiva da etapa 2.** Foi mantido, sem alterações,
  como referência para os testes cruzados (`AnalisadorSintatico`).
