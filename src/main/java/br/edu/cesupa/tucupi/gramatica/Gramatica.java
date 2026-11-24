package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.TokenType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gramatica livre de contexto lida de um texto no formato BNF abaixo.
 *
 * <pre>
 *   # comentario (linha que comeca com #)
 *   regra   -> alt1 | alt2
 *   alt1    -> "palavra" IDENTIFICADOR eps        (eps = corpo vazio)
 *   | alt3                                        (linha que comeca com | continua a regra)
 * </pre>
 *
 * <ul>
 *   <li>{@code "texto"} entre aspas e um terminal de palavra reservada, operador
 *       ou delimitador; o texto e traduzido para o {@link TokenType} pelo mapa
 *       recebido em {@link #ler}.</li>
 *   <li>Palavra em MAIUSCULAS que e um nome de {@link TokenType} (ex.:
 *       {@code IDENTIFICADOR}, {@code LIT_INTEIRO}) e um terminal de classe.</li>
 *   <li>Qualquer outra palavra e um nao-terminal.</li>
 *   <li>O primeiro nao-terminal da primeira regra e o simbolo inicial.</li>
 * </ul>
 */
public final class Gramatica {

    private final String inicial;
    private final List<Producao> producoes;
    private final Map<String, List<Producao>> porCabeca = new LinkedHashMap<>();
    private final Set<Simbolo> terminais = new LinkedHashSet<>();

    private Gramatica(String inicial, List<Producao> producoes) {
        this.inicial = inicial;
        this.producoes = List.copyOf(producoes);
        for (Producao p : producoes) {
            porCabeca.computeIfAbsent(p.cabeca().nome(), k -> new ArrayList<>()).add(p);
            for (Simbolo s : p.corpo()) {
                if (s.ehTerminal()) {
                    terminais.add(s);
                }
            }
        }
    }

    /**
     * Le a gramatica. Falha com {@link IllegalArgumentException} se houver
     * erro de sintaxe no texto, lexema desconhecido ou nao-terminal sem regra.
     */
    public static Gramatica ler(String texto, Map<String, TokenType> lexemas) {
        List<String> regras = new ArrayList<>();
        for (String linha : texto.split("\\R")) {
            String t = linha.strip();
            if (t.isEmpty() || t.startsWith("#")) {
                continue;
            }
            if (t.startsWith("|") && !regras.isEmpty()) {
                regras.set(regras.size() - 1, regras.get(regras.size() - 1) + " " + t);
            } else {
                regras.add(t);
            }
        }

        List<Producao> producoes = new ArrayList<>();
        String inicial = null;
        for (String regra : regras) {
            int seta = regra.indexOf("->");
            if (seta <= 0) {
                throw new IllegalArgumentException("regra sem \"->\": " + regra);
            }
            String cabeca = regra.substring(0, seta).strip();
            if (inicial == null) {
                inicial = cabeca;
            }
            for (List<String> alternativa : alternativas(regra.substring(seta + 2), regra)) {
                List<Simbolo> corpo = new ArrayList<>();
                for (String palavra : alternativa) {
                    if (palavra.equals("eps")) {
                        continue;
                    }
                    corpo.add(simbolo(palavra, lexemas, regra));
                }
                producoes.add(new Producao(producoes.size(), Simbolo.naoTerminal(cabeca), corpo));
            }
        }
        if (inicial == null) {
            throw new IllegalArgumentException("gramatica vazia");
        }
        Gramatica g = new Gramatica(inicial, producoes);
        g.validar();
        return g;
    }

    /** Divide o lado direito em alternativas, respeitando as aspas. */
    private static List<List<String>> alternativas(String lado, String regra) {
        List<List<String>> alts = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        int i = 0;
        while (i < lado.length()) {
            char c = lado.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '|') {
                alts.add(atual);
                atual = new ArrayList<>();
                i++;
            } else if (c == '"') {
                int fim = lado.indexOf('"', i + 1);
                if (fim < 0) {
                    throw new IllegalArgumentException("aspas sem fechamento em: " + regra);
                }
                atual.add(lado.substring(i, fim + 1));
                i = fim + 1;
            } else {
                int fim = i;
                while (fim < lado.length() && !Character.isWhitespace(lado.charAt(fim))
                        && lado.charAt(fim) != '|') {
                    fim++;
                }
                atual.add(lado.substring(i, fim));
                i = fim;
            }
        }
        alts.add(atual);
        return alts;
    }

    private static Simbolo simbolo(String palavra, Map<String, TokenType> lexemas, String regra) {
        if (palavra.startsWith("\"")) {
            String lexema = palavra.substring(1, palavra.length() - 1);
            TokenType tipo = lexemas.get(lexema);
            if (tipo == null) {
                throw new IllegalArgumentException("lexema \"" + lexema + "\" desconhecido em: " + regra);
            }
            return Simbolo.terminal(tipo, palavra);
        }
        if (palavra.equals(palavra.toUpperCase()) && existeTokenType(palavra)) {
            TokenType tipo = TokenType.valueOf(palavra);
            return Simbolo.terminal(tipo, palavra);
        }
        return Simbolo.naoTerminal(palavra);
    }

    private static boolean existeTokenType(String nome) {
        for (TokenType t : TokenType.values()) {
            if (t.name().equals(nome)) {
                return true;
            }
        }
        return false;
    }

    private void validar() {
        for (Producao p : producoes) {
            for (Simbolo s : p.corpo()) {
                if (!s.ehTerminal() && !porCabeca.containsKey(s.nome())) {
                    throw new IllegalArgumentException(
                            "nao-terminal \"" + s.nome() + "\" usado mas sem regra em: " + p);
                }
            }
        }
    }

    public Simbolo inicial() {
        return Simbolo.naoTerminal(inicial);
    }

    public List<Producao> producoes() {
        return producoes;
    }

    public List<Producao> producoesDe(String naoTerminal) {
        return porCabeca.getOrDefault(naoTerminal, List.of());
    }

    public Set<String> naoTerminais() {
        return porCabeca.keySet();
    }

    public Set<Simbolo> terminais() {
        return terminais;
    }

    /** Lista numerada de todas as producoes. */
    public String comoTexto() {
        StringBuilder sb = new StringBuilder();
        for (Producao p : producoes) {
            sb.append(String.format("  (%3d)  %s%n", p.id(), p));
        }
        return sb.toString();
    }
}
