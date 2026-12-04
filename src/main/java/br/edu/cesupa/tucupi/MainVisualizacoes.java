package br.edu.cesupa.tucupi;

import br.edu.cesupa.tucupi.backtracking.AnalisadorBacktracking;
import br.edu.cesupa.tucupi.cyk.AnalisadorCYK;
import br.edu.cesupa.tucupi.gramatica.CadeiaDeTokens;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Rastro;
import br.edu.cesupa.tucupi.gramatica.ResultadoAnalise;
import br.edu.cesupa.tucupi.preditivo.AnalisadorPreditivo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gera os dados da pagina de visualizacoes da AV2 ({@code visualizacoes/index.html}).
 *
 * <p>Roda os tres metodos sobre o MESMO arquivo e grava {@code visualizacoes/dados.js}
 * com os numeros reais da execucao:</p>
 * <ul>
 *   <li>preditivo: um passo por funcao chamada (funcao, token olhado, regra, motivo
 *       FIRST/FOLLOW e tokens consumidos), reconstruido da arvore de derivacao e da
 *       lista de producoes aplicadas, que estao na mesma ordem (pre-ordem);</li>
 *   <li>backtracking: a lista de retrocessos (para as barras de tokens relidos por regra);</li>
 *   <li>CYK: cada celula nao vazia, com a combinacao (regra e k) de cada nao terminal;</li>
 *   <li>os contadores de custo de cada metodo.</li>
 * </ul>
 *
 * <p>Uso: {@code java -cp out br.edu.cesupa.tucupi.MainVisualizacoes [arquivo.tcp] [pasta-saida]}.
 * Padrao: {@code exemplos/07_demo_backtracking.tcp} e {@code visualizacoes/}.</p>
 */
public final class MainVisualizacoes {

    private MainVisualizacoes() {
    }

    public static void main(String[] args) throws IOException {
        Path arquivo = Path.of(args.length > 0 ? args[0] : "exemplos/07_demo_backtracking.tcp");
        Path pasta = Path.of(args.length > 1 ? args[1] : "visualizacoes");
        String fonte = Files.readString(arquivo, StandardCharsets.UTF_8);
        CadeiaDeTokens cadeia = CadeiaDeTokens.deTexto(fonte);
        if (!cadeia.lexicamenteValida()) {
            System.err.println("erro léxico em " + arquivo + ": os analisadores sintáticos não rodam.");
            System.exit(1);
        }

        Json j = new Json();
        j.abre('{');
        j.campo("arquivo").texto(arquivo.toString().replace('\\', '/'));
        j.campo("fonte").texto(fonte.strip());
        j.campo("tokens").abre('[');
        for (int i = 0; i < cadeia.tamanho(); i++) {
            Token t = cadeia.get(i);
            j.abre('{');
            j.campo("pos").num(i);
            j.campo("lexema").texto(CadeiaDeTokens.rotulo(t));
            j.campo("tipo").texto(t.tipo().name());
            j.campo("linha").num(t.linha());
            j.campo("coluna").num(t.coluna());
            j.fecha('}');
        }
        j.fecha(']');

        preditivo(j, cadeia);
        backtracking(j, cadeia);
        cyk(j, cadeia);
        j.fecha('}');

        Files.createDirectories(pasta);
        Path saida = pasta.resolve("dados.js");
        Files.writeString(saida, "// Gerado por MainVisualizacoes a partir de " + arquivo
                + ". Nao editar: rode \"make visualizacoes\".\nwindow.DADOS = " + j + ";\n",
                StandardCharsets.UTF_8);
        System.out.println("dados gravados em " + saida);
        System.out.println("abra no navegador: " + pasta.resolve("index.html").toAbsolutePath());
    }

    // ------------------------------------------------------------------
    // preditivo: tabela de passos
    // ------------------------------------------------------------------

    private static void preditivo(Json j, CadeiaDeTokens cadeia) {
        AnalisadorPreditivo pred = new AnalisadorPreditivo();
        ResultadoAnalise r = pred.analisar(cadeia, Rastro.desligado());
        j.campo("preditivo").abre('{');
        resultado(j, r);
        j.campo("passos").abre('[');
        if (r.aceito()) {
            Gramatica ll1 = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
            Percurso p = new Percurso(cadeia, pred.derivacao(), ll1, j);
            p.visitar(r.arvore(), 0);
            if (p.indice != pred.derivacao().size()) {
                throw new IllegalStateException("árvore e derivação do preditivo fora de sincronia");
            }
        }
        j.fecha(']');
        j.fecha('}');
    }

    /**
     * Percorre a arvore em pre-ordem, na mesma ordem em que as funcoes foram
     * chamadas: o k-esimo no interno usou a k-esima producao da derivacao.
     */
    private static final class Percurso {
        final CadeiaDeTokens cadeia;
        final List<Producao> derivacao;
        final Gramatica gramatica;
        final Json j;
        int pos;
        int indice;

        Percurso(CadeiaDeTokens cadeia, List<Producao> derivacao, Gramatica gramatica, Json j) {
            this.cadeia = cadeia;
            this.derivacao = derivacao;
            this.gramatica = gramatica;
            this.j = j;
        }

        void visitar(NoSintatico no, int prof) {
            Producao p = derivacao.get(indice++);
            if (!p.cabeca().nome().equals(no.tipo())) {
                throw new IllegalStateException("esperava " + p.cabeca() + ", veio " + no.tipo());
            }
            int numero = indice;
            int olhou = pos;
            // tokens consumidos por ESTA funcao (filhos terminais), na ordem
            List<int[]> consumidos = new ArrayList<>();
            j.abre('{');
            j.campo("n").num(numero);
            j.campo("prof").num(prof);
            j.campo("funcao").texto(no.tipo());
            j.campo("pos").num(olhou);
            j.campo("olhou").texto(CadeiaDeTokens.rotulo(cadeia.get(olhou)));
            j.campo("regraId").num(p.id());
            j.campo("regra").texto(p.toString());
            j.campo("motivo").texto(p.vazia() ? "FOLLOW" : "FIRST");
            j.campo("alternativas").num(gramatica.producoesDe(no.tipo()).size());
            // os consumos sao conhecidos ao percorrer os filhos; o JSON do passo
            // fecha antes dos passos filhos, entao contamos primeiro os terminais diretos
            int cursor = pos;
            for (NoSintatico f : no.filhos()) {
                if (terminal(f)) {
                    consumidos.add(new int[] {cursor});
                    cursor++;
                } else {
                    cursor += terminaisAbaixo(f);
                }
            }
            j.campo("consumiu").abre('[');
            for (int[] c : consumidos) {
                j.abre('{');
                j.campo("pos").num(c[0]);
                j.campo("lexema").texto(CadeiaDeTokens.rotulo(cadeia.get(c[0])));
                j.fecha('}');
            }
            j.fecha(']');
            j.fecha('}');
            for (NoSintatico f : no.filhos()) {
                if (terminal(f)) {
                    pos++;
                } else {
                    visitar(f, prof + 1);
                }
            }
        }

        static boolean terminal(NoSintatico no) {
            return no.valor() != null && no.filhos().isEmpty();
        }

        static int terminaisAbaixo(NoSintatico no) {
            if (terminal(no)) {
                return 1;
            }
            int s = 0;
            for (NoSintatico f : no.filhos()) {
                s += terminaisAbaixo(f);
            }
            return s;
        }
    }

    // ------------------------------------------------------------------
    // backtracking: retrocessos
    // ------------------------------------------------------------------

    private static void backtracking(Json j, CadeiaDeTokens cadeia) {
        AnalisadorBacktracking back = new AnalisadorBacktracking();
        ResultadoAnalise r = back.analisar(cadeia, Rastro.desligado());
        j.campo("backtracking").abre('{');
        resultado(j, r);
        j.campo("retrocessos").abre('[');
        for (AnalisadorBacktracking.Retrocesso e : back.eventos()) {
            j.abre('{');
            j.campo("naoTerminal").texto(e.naoTerminal());
            j.campo("pos").num(e.pos());
            j.campo("alternativa").num(e.alternativa());
            j.campo("total").num(e.total());
            j.campo("regraId").num(e.producao().id());
            j.campo("regra").texto(e.producao().toString());
            j.campo("devolvidos").num(e.consumidos());
            j.campo("trecho").texto(e.trecho());
            j.campo("falhaPos").num(e.falhaPos());
            j.campo("encontrado").texto(e.encontrado());
            j.campo("etapaPosterior").bool(e.etapaPosterior());
            j.fecha('}');
        }
        j.fecha(']');
        j.fecha('}');
    }

    // ------------------------------------------------------------------
    // CYK: celulas
    // ------------------------------------------------------------------

    private static void cyk(Json j, CadeiaDeTokens cadeia) {
        AnalisadorCYK cyk = new AnalisadorCYK();
        ResultadoAnalise r = cyk.analisar(cadeia, Rastro.desligado());
        int n = cadeia.tamanho();
        j.campo("cyk").abre('{');
        resultado(j, r);
        j.campo("n").num(n);
        j.campo("celulas").abre('[');
        for (int i = 0; i < n; i++) {
            for (int k = i; k < n; k++) {
                List<AnalisadorCYK.EntradaCelula> es = cyk.entradas(i, k);
                if (es.isEmpty()) {
                    continue;
                }
                j.abre('{');
                j.campo("i").num(i);
                j.campo("j").num(k);
                j.campo("usada").bool(cyk.usadaNaDerivacao(i, k));
                j.campo("entradas").abre('[');
                for (AnalisadorCYK.EntradaCelula e : es) {
                    j.abre('{');
                    j.campo("nt").texto(e.naoTerminal());
                    j.campo("regra").texto(e.regra());
                    j.campo("k").num(e.k());
                    j.campo("esq").texto(e.esquerda());
                    j.campo("dir").texto(e.direita());
                    j.campo("significado").texto(e.significado());
                    j.fecha('}');
                }
                j.fecha(']');
                j.fecha('}');
            }
        }
        j.fecha(']');
        j.fecha('}');
    }

    private static void resultado(Json j, ResultadoAnalise r) {
        j.campo("metodo").texto(r.metodo());
        j.campo("aceito").bool(r.aceito());
        j.campo("mensagem").texto(r.mensagem());
        j.campo("estatisticas").abre('{');
        for (Map.Entry<String, Object> e : r.estatisticas().entrySet()) {
            j.campo(e.getKey());
            if (e.getValue() instanceof Number num) {
                j.num(num.longValue());
            } else {
                j.texto(String.valueOf(e.getValue()));
            }
        }
        j.fecha('}');
    }

    // ------------------------------------------------------------------
    // JSON minimo (sem biblioteca)
    // ------------------------------------------------------------------

    private static final class Json {
        private final StringBuilder sb = new StringBuilder();
        private boolean precisaVirgula;

        Json abre(char c) {
            separa();
            sb.append(c);
            precisaVirgula = false;
            return this;
        }

        Json fecha(char c) {
            sb.append(c);
            precisaVirgula = true;
            return this;
        }

        Json campo(String nome) {
            separa();
            escreve(nome);
            sb.append(':');
            precisaVirgula = false;
            return this;
        }

        Json texto(String s) {
            separa();
            if (s == null) {
                sb.append("null");
            } else {
                escreve(s);
            }
            precisaVirgula = true;
            return this;
        }

        Json num(long v) {
            separa();
            sb.append(v);
            precisaVirgula = true;
            return this;
        }

        Json bool(boolean v) {
            separa();
            sb.append(v);
            precisaVirgula = true;
            return this;
        }

        private void separa() {
            if (precisaVirgula) {
                sb.append(',');
                precisaVirgula = false;
            }
        }

        private void escreve(String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    case '<' -> sb.append("\\u003c");   // seguro dentro de <script>
                    default -> {
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            sb.append('"');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
