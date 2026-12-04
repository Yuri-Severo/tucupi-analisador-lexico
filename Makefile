# ---------------------------------------------------------------------------
# Tucupi -- analisador lexico (JFlex) + analisador sintatico (descida recursiva)
#
# Alvos que funcionam OFFLINE (usam o TucupiLexer.java ja versionado em gen/):
#   make            = make demo
#   make demo       compila e roda o parser no caso aceito e no rejeitado
#   make compilar   compila src/main/java + gen/ (+ testes) em out/
#   make tabela     tabela de lexemas e tokens (etapa lexica) do exemplo da demo
#   make sintatico  roda o parser sobre todos os exemplos/*.tcp
#   make exemplos   roda o analisador LEXICO sobre os exemplos 01..03
#   make analisadores  LL(1) e SLR(1): gramaticas, FIRST/FOLLOW, tabelas, itens LR(0)
#   make testes     executa os testes do parser (testes/sintatico/) e dos LL(1)/SLR(1)
#   make saidas     regrava docs/saidas/*.txt com as saidas atuais
#   make bench      mede a vazao do analisador lexico
#   make limpar     remove apenas out/ (NAO apaga o scanner gerado)
#
# AV2 -- tres metodos sobre a MESMA cadeia de tokens (preditivo, backtracking, CYK):
#   make av2            demonstracao: entrada valida (07, provoca retrocesso) e invalida (08)
#   make av2-valido     so a entrada valida da demonstracao, com o passo a passo
#   make av2-invalido   so a entrada invalida (prefixo valido + token extra)
#   make av2-vazia      a cadeia vazia (tratada a parte no CYK)
#   make comparar       tabela: tokens, esperado e obtido nos 3 metodos, para todas as entradas
#   make gramaticas     GLC de referencia e as gramaticas adaptadas de cada metodo (inclui a FNC)
#   make visualizacoes  gera visualizacoes/dados.js (exemplo 07); abra visualizacoes/index.html no navegador
#   make erro-lexico    LL(1): mostra o erro lexico de exemplos/02_erros.tcp
#   make erro-sintatico LL(1): mostra o erro sintatico de exemplos/05_sintatico_erro.tcp
#
# Alvos que precisam de internet na primeira vez (baixam o JFlex):
#   make gerar      regenera gen/.../TucupiLexer.java a partir do tucupi.flex
#   make completo   gerar + compilar + exemplos + demo
#   make limpar-tudo  remove out/, gen/ e ferramentas/ (exige "make gerar" depois)
# ---------------------------------------------------------------------------

JFLEX_VERSAO = 1.9.1
JFLEX_JAR    = ferramentas/jflex-full-$(JFLEX_VERSAO).jar
JFLEX_URL    = https://github.com/jflex-de/jflex/releases/download/v$(JFLEX_VERSAO)/jflex-$(JFLEX_VERSAO).tar.gz

PACOTE_DIR   = br/edu/cesupa/tucupi
LEXER_GERADO = gen/$(PACOTE_DIR)/TucupiLexer.java
PKG          = br.edu.cesupa.tucupi

.PHONY: all demo tabela compilar sintatico analisadores exemplos testes saidas bench gerar completo limpar limpar-tudo erro-lexico erro-sintatico av2 av2-valido av2-invalido av2-vazia comparar gramaticas visualizacoes

all: demo

# --- JFlex (somente para regenerar o scanner) ------------------------------
$(JFLEX_JAR):
	@mkdir -p ferramentas
	@echo ">> baixando JFlex $(JFLEX_VERSAO)"
	@curl -sSL -o ferramentas/jflex.tar.gz "$(JFLEX_URL)"
	@tar xzf ferramentas/jflex.tar.gz -C ferramentas \
		jflex-$(JFLEX_VERSAO)/lib/jflex-full-$(JFLEX_VERSAO).jar --strip-components=2
	@rm -f ferramentas/jflex.tar.gz
	@echo ">> JFlex pronto em $(JFLEX_JAR)"

gerar: $(JFLEX_JAR)
	@mkdir -p gen/$(PACOTE_DIR)
	java -jar $(JFLEX_JAR) --nobak -d gen/$(PACOTE_DIR) src/main/jflex/$(PACOTE_DIR)/tucupi.flex

# --- compilacao (offline) --------------------------------------------------
compilar:
	@test -f $(LEXER_GERADO) || { echo "!! $(LEXER_GERADO) ausente: rode 'make gerar' (precisa de internet)"; exit 1; }
	@mkdir -p out
	javac -encoding UTF-8 -d out $(shell find src/main/java src/test/java gen -name '*.java')

# --- demonstracao da etapa sintatica ---------------------------------------
demo: compilar
	@echo ""
	@echo "############ CASO ACEITO: exemplos/04_sintatico_valido.tcp ############"
	@java -cp out $(PKG).MainSintatico --tokens exemplos/04_sintatico_valido.tcp || true
	@echo ""
	@echo "############ CASO REJEITADO: exemplos/05_sintatico_erro.tcp ############"
	@java -cp out $(PKG).MainSintatico --tokens exemplos/05_sintatico_erro.tcp || true
	@echo ""
	@echo "############ LL(1) e SLR(1): exemplos/06_requisitos_minimos.tcp ############"
	@java -cp out $(PKG).MainAnalisadores --resumo exemplos/06_requisitos_minimos.tcp || true

# --- erros mostrados pelo analisador LL(1) -----------------------------------
erro-lexico: compilar
	@echo "############ LL(1) -- erro LEXICO: exemplos/02_erros.tcp ############"
	@java -cp out $(PKG).MainAnalisadores --so-ll1 --ascii exemplos/02_erros.tcp || true

erro-sintatico: compilar
	@echo "############ LL(1) -- erro SINTATICO: exemplos/05_sintatico_erro.tcp ############"
	@java -cp out $(PKG).MainAnalisadores --so-ll1 --ascii exemplos/05_sintatico_erro.tcp || true

# --- AV2: descendente preditivo, descendente com backtracking e CYK ---------
AV2 = java -cp out $(PKG).MainTresMetodos

av2: compilar
	@$(AV2) exemplos/07_demo_backtracking.tcp || true
	@$(AV2) exemplos/08_demo_invalido.tcp || true

av2-valido: compilar
	@$(AV2) exemplos/07_demo_backtracking.tcp || true

av2-invalido: compilar
	@$(AV2) exemplos/08_demo_invalido.tcp || true

av2-vazia: compilar
	@$(AV2) testes/av2/invalidos/04_entrada_vazia.tcp || true

comparar: compilar
	@$(AV2) --comparar testes/av2 testes/sintatico exemplos

gramaticas: compilar
	@$(AV2) --gramaticas

visualizacoes: compilar
	@java -cp out $(PKG).MainVisualizacoes exemplos/07_demo_backtracking.tcp visualizacoes

tabela: compilar
	@java -cp out $(PKG).Main exemplos/04_sintatico_valido.tcp || true

analisadores: compilar
	@java -cp out $(PKG).MainAnalisadores --relatorio

sintatico: compilar
	@for f in exemplos/*.tcp; do \
		echo ""; echo "############ $$f ############"; \
		java -cp out $(PKG).MainSintatico "$$f" || true; \
	done

# --- etapa lexica (preservada) ---------------------------------------------
exemplos: compilar
	@echo ""
	@echo "############ 01_valido.tcp ############"
	@java -cp out $(PKG).Main exemplos/01_valido.tcp || true
	@echo ""
	@echo "############ 02_erros.tcp ############"
	@java -cp out $(PKG).Main --sem-tabela exemplos/02_erros.tcp || true
	@echo ""
	@echo "############ 03_unicode.tcp ############"
	@java -cp out $(PKG).Main exemplos/03_unicode.tcp || true

testes: compilar
	@java -cp out $(PKG).TestesSintaticos testes/sintatico
	@java -cp out $(PKG).TestesLL1SLR testes/sintatico
	@java -cp out $(PKG).TestesAV2 testes/av2 testes/sintatico exemplos

saidas: compilar
	@mkdir -p docs/saidas
	@java -cp out $(PKG).Main exemplos/01_valido.tcp  > docs/saidas/01_valido.txt  || true
	@java -cp out $(PKG).Main exemplos/02_erros.tcp   > docs/saidas/02_erros.txt   || true
	@java -cp out $(PKG).Main exemplos/03_unicode.tcp > docs/saidas/03_unicode.txt || true
	@java -cp out $(PKG).Main --json exemplos/03_unicode.tcp > docs/saidas/03_unicode.json || true
	@java -cp out $(PKG).Main --bench 20000 > docs/saidas/benchmark.txt || true
	@java -cp out $(PKG).Main exemplos/04_sintatico_valido.tcp > docs/saidas/lexico_demo.txt || true
	@java -cp out $(PKG).MainSintatico --tokens exemplos/04_sintatico_valido.tcp > docs/saidas/sintatico_valido.txt || true
	@java -cp out $(PKG).MainSintatico --tokens exemplos/05_sintatico_erro.tcp   > docs/saidas/sintatico_erro.txt   || true
	@java -cp out $(PKG).TestesSintaticos testes/sintatico > docs/saidas/testes_sintaticos.txt || true
	@java -cp out $(PKG).TestesLL1SLR testes/sintatico > docs/saidas/testes_ll1_slr.txt || true
	@java -cp out $(PKG).MainAnalisadores --relatorio > docs/saidas/ll1_slr_relatorio.txt || true
	@java -cp out $(PKG).MainAnalisadores exemplos/06_requisitos_minimos.tcp > docs/saidas/ll1_slr_exemplo06.txt || true
	@$(AV2) exemplos/07_demo_backtracking.tcp > docs/saidas/av2_demo_valido.txt || true
	@$(AV2) --passos exemplos/07_demo_backtracking.tcp > docs/saidas/av2_demo_valido_passos.txt || true
	@$(AV2) exemplos/08_demo_invalido.tcp > docs/saidas/av2_demo_invalido.txt || true
	@$(AV2) testes/av2/invalidos/04_entrada_vazia.tcp > docs/saidas/av2_cadeia_vazia.txt || true
	@$(AV2) --comparar testes/av2 testes/sintatico exemplos > docs/saidas/av2_comparacao.txt || true
	@$(AV2) --gramaticas > docs/saidas/av2_gramaticas.txt || true
	@java -cp out $(PKG).TestesAV2 testes/av2 testes/sintatico exemplos > docs/saidas/testes_av2.txt || true
	@echo ">> saidas regravadas em docs/saidas/"

bench: compilar
	@java -cp out $(PKG).Main --bench 20000

completo: gerar compilar exemplos demo

limpar:
	rm -rf out

limpar-tudo:
	rm -rf out gen ferramentas
