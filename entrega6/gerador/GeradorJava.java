package gerador;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import quinas.node.*;
import semantico.AnalisadorSemantico;
import semantico.Tipo;

/**
 * Gerador de codigo: traduz a AST de um programa Quinas (ja validado pelo
 * analisador semantico) para um programa Java equivalente.
 *
 * Mapeamento principal
 * --------------------
 *  numero / booleano ............ double / boolean
 *  funcao Quinas ................ metodo static (mesmo nome)
 *  parametro numero xx .......... parametro final double xx
 *  parametro-funcao Op [numero] . parametro de uma interface funcional gerada
 *                                 (ex.: Funcao_N_N), chamado com Op.aplicar(...)
 *  funcao passada como argumento  referencia de metodo (Classe::Nome)
 *  constante [ numero XX [e] ] .. variavel local final double XX = e;
 *  guarda [ || c = r ... || # = s ]
 *       - no fim de uma funcao/bloco: if / else if / else com return
 *       - dentro de uma expressao:    operador ternario  c ? r : s
 *  bloco [ decl* exp ]
 *       - no fim de uma funcao/bloco: declaracoes + return
 *       - dentro de uma expressao:    lambda executada na hora
 *                                     ((DoubleSupplier) () -> { ... }).getAsDouble()
 *  ++ (ponto de entrada) ........ main() chama a funcao e imprime o resultado
 *
 * Como em Java uma variavel local nao pode ocultar outra do mesmo metodo
 * (nem dentro de lambdas), constantes ou parametros com o mesmo nome de outro
 * simbolo ja usado no metodo recebem um sufixo (_2, _3, ...). Nomes que sao
 * palavras reservadas do Java recebem o sufixo "_".
 */
public class GeradorJava {

    private static final Set<String> RESERVADAS = new HashSet<String>(Arrays.asList(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
        "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
        "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
        "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
        "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
        "volatile", "while", "true", "false", "null", "var", "yield", "record", "sealed", "permits"));

    private static final String IND = "    ";

    /** Informacoes de um nome visivel durante a geracao. */
    private static final class Nome {
        final String java;
        final boolean funcaoGlobal;
        Nome(String java, boolean funcaoGlobal) { this.java = java; this.funcaoGlobal = funcaoGlobal; }
    }

    private final AnalisadorSemantico semantico;
    private final String nomeClasse;
    private final String arquivoOrigem;

    /** Pilha de escopos (mesma estrutura de escopos da analise semantica). */
    private final Deque<Map<String, Nome>> escopos = new ArrayDeque<Map<String, Nome>>();
    /** Nomes Java ja usados no metodo atual (para evitar ocultamento proibido em Java). */
    private Set<String> nomesDoMetodo = new HashSet<String>();
    /** Interfaces funcionais necessarias, indexadas pelo nome gerado. */
    private final Map<String, Tipo> interfaces = new LinkedHashMap<String, Tipo>();

    public GeradorJava(AnalisadorSemantico semantico, String nomeClasse, String arquivoOrigem) {
        this.semantico = semantico;
        this.nomeClasse = nomeClasse;
        this.arquivoOrigem = arquivoOrigem;
    }

    // ================================================================ programa

    public String gerar(Start arvore) {
        APrograma programa = (APrograma) arvore.getPPrograma();

        // escopo global: todas as funcoes
        Map<String, Nome> global = new HashMap<String, Nome>();
        ADecFuncao entrada = null;
        for (PDecFuncao d : programa.getDecFuncao()) {
            ADecFuncao f = (ADecFuncao) d;
            global.put(f.getIdFuncao().getText(), new Nome(f.getIdFuncao().getText(), true));
            if (f.getPontoEntrada() != null && entrada == null) entrada = f;
        }
        escopos.push(global);

        StringBuilder metodos = new StringBuilder();
        for (PDecFuncao d : programa.getDecFuncao()) {
            metodos.append(gerarFuncao((ADecFuncao) d)).append('\n');
        }

        StringBuilder sb = new StringBuilder();
        sb.append("// Codigo Java gerado automaticamente pelo compilador Quinas (grupo 2)\n");
        sb.append("// a partir do arquivo: ").append(arquivoOrigem).append("\n\n");
        sb.append("public class ").append(nomeClasse).append(" {\n\n");

        if (!interfaces.isEmpty()) {
            sb.append(IND).append("// ---- tipos de funcao usados em parametros (funcoes de alta ordem)\n");
            for (Map.Entry<String, Tipo> e : interfaces.entrySet()) {
                sb.append(IND).append("// ").append(e.getValue()).append('\n');
                sb.append(IND).append("interface ").append(e.getKey()).append(" { ")
                  .append(tipoJava(e.getValue().getRetorno())).append(" aplicar(");
                List<Tipo> ps = e.getValue().getParametros();
                for (int i = 0; i < ps.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(tipoJava(ps.get(i))).append(" a").append(i + 1);
                }
                sb.append("); }\n\n");
            }
        }

        sb.append(IND).append("// ---- funcoes do programa\n\n");
        sb.append(metodos);

        sb.append(IND).append("// ---- operacoes auxiliares da linguagem\n\n");
        sb.append(IND).append("/** Divisao inteira (//): quociente arredondado para baixo. */\n");
        sb.append(IND).append("static double divisaoInteira(double a, double b) { return java.lang.Math.floor(a / b); }\n\n");
        sb.append(IND).append("/** Resto (\\): coerente com a divisao inteira. */\n");
        sb.append(IND).append("static double resto(double a, double b) { return a - b * java.lang.Math.floor(a / b); }\n\n");
        sb.append(IND).append("/** Escreve valores no formato da linguagem (V/F e virgula decimal). */\n");
        sb.append(IND).append("static String formatar(boolean v) { return v ? \"V\" : \"F\"; }\n\n");
        sb.append(IND).append("static String formatar(double v) {\n");
        sb.append(IND).append(IND).append("if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);\n");
        sb.append(IND).append(IND).append("return String.valueOf(v).replace('.', ',');\n");
        sb.append(IND).append("}\n\n");

        sb.append(IND).append("public static void main(String[] args) {\n");
        if (entrada != null) {
            sb.append(IND).append(IND).append("System.out.println(formatar(")
              .append(entrada.getIdFuncao().getText()).append("()));\n");
        }
        sb.append(IND).append("}\n");
        sb.append("}\n");

        escopos.pop();
        return sb.toString();
    }

    // ================================================================ funcoes

    private String gerarFuncao(ADecFuncao f) {
        nomesDoMetodo = new HashSet<String>();
        Map<String, Nome> escopo = new HashMap<String, Nome>();
        escopos.push(escopo);

        Tipo tipoFuncao = AnalisadorSemantico.tipoDaFuncao(f);
        StringBuilder assinatura = new StringBuilder();
        List<PParametro> params = f.getParametro();
        for (int i = 0; i < params.size(); i++) {
            PParametro p = params.get(i);
            Tipo tp = tipoFuncao.getParametros().get(i);
            String nomeQuinas = (p instanceof ATipoIdParametro)
                    ? ((ATipoIdParametro) p).getId().getText()
                    : ((AAssinatura) ((AAssinaturaParametro) p).getAssinatura()).getIdFuncao().getText();
            String nomeJava = declararLocal(nomeQuinas);
            escopo.put(nomeQuinas, new Nome(nomeJava, false));
            if (i > 0) assinatura.append(", ");
            assinatura.append("final ").append(tipoJava(tp)).append(' ').append(nomeJava);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(IND).append("// ").append(f.getPontoEntrada() != null ? "++ " : "")
          .append(f.getIdFuncao().getText()).append(" : ").append(tipoFuncao).append('\n');
        sb.append(IND).append("static ").append(tipoJava(tipoFuncao.getRetorno())).append(' ')
          .append(f.getIdFuncao().getText()).append('(').append(assinatura).append(") {\n");
        gerarRetorno(f.getExp(), sb, 2);
        sb.append(IND).append("}\n");

        escopos.pop();
        return sb.toString();
    }

    /**
     * Gera comandos que calculam a expressao e a retornam (posicao final de
     * uma funcao ou de um bloco). Aqui guardas viram if/else e blocos viram
     * declaracoes de variaveis locais, deixando o codigo mais legivel.
     */
    private void gerarRetorno(PExp e, StringBuilder sb, int nivel) {
        String ind = indent(nivel);
        if (e instanceof AParentesisExp) {
            gerarRetorno(((AParentesisExp) e).getExp(), sb, nivel);
        } else if (e instanceof ABlocoExpExp) {
            ABlocoExp b = (ABlocoExp) ((ABlocoExpExp) e).getBlocoExp();
            escopos.push(new HashMap<String, Nome>());
            for (PDecCons pd : b.getDecCons()) {
                ADecCons d = (ADecCons) pd;
                sb.append(ind).append(declaracaoConstante(d, nivel)).append('\n');
            }
            gerarRetorno(b.getExp(), sb, nivel);
            escopos.pop();
        } else if (e instanceof AGuardaExp) {
            AGuarda g = (AGuarda) ((AGuardaExp) e).getGuarda();
            boolean primeira = true;
            for (PClausula pc : g.getClausula()) {
                AClausula c = (AClausula) pc;
                sb.append(primeira ? ind + "if (" : " else if (")
                  .append(semParenteses(exp(c.getCondicao(), nivel))).append(") {\n");
                gerarRetorno(c.getRetorno(), sb, nivel + 1);
                sb.append(ind).append('}');
                primeira = false;
            }
            sb.append(" else {\n");
            gerarRetorno(g.getSenao(), sb, nivel + 1);
            sb.append(ind).append("}\n");
        } else {
            sb.append(ind).append("return ").append(semParenteses(exp(e, nivel))).append(";\n");
        }
    }

    private String declaracaoConstante(ADecCons d, int nivel) {
        String nomeQuinas = d.getIdConst().getText();
        Tipo t = AnalisadorSemantico.converter(d.getTipo());
        // a expressao e gerada ANTES de a constante entrar no escopo
        String valor = semParenteses(exp(d.getExp(), nivel));
        String nomeJava = declararLocal(nomeQuinas);
        escopos.peek().put(nomeQuinas, new Nome(nomeJava, false));
        return "final " + tipoJava(t) + " " + nomeJava + " = " + valor + ";";
    }

    // ============================================================ expressoes

    /** Traduz uma expressao Quinas para uma expressao Java. */
    private String exp(PExp e, int nivel) {
        // operadores binarios
        if (e instanceof AOuExp)            return bin(((AOuExp) e).getEsq(), "||", ((AOuExp) e).getDir(), nivel);
        if (e instanceof AEExp)             return bin(((AEExp) e).getEsq(), "&&", ((AEExp) e).getDir(), nivel);
        if (e instanceof AIgualdadeExp)     return bin(((AIgualdadeExp) e).getEsq(), "==", ((AIgualdadeExp) e).getDir(), nivel);
        if (e instanceof AMenorExp)         return bin(((AMenorExp) e).getEsq(), "<", ((AMenorExp) e).getDir(), nivel);
        if (e instanceof AMaiorExp)         return bin(((AMaiorExp) e).getEsq(), ">", ((AMaiorExp) e).getDir(), nivel);
        if (e instanceof ASomaExp)          return bin(((ASomaExp) e).getEsq(), "+", ((ASomaExp) e).getDir(), nivel);
        if (e instanceof ASubtracaoExp)     return bin(((ASubtracaoExp) e).getEsq(), "-", ((ASubtracaoExp) e).getDir(), nivel);
        if (e instanceof AMultiplicacaoExp) return bin(((AMultiplicacaoExp) e).getEsq(), "*", ((AMultiplicacaoExp) e).getDir(), nivel);
        if (e instanceof ADivisaoExp)       return bin(((ADivisaoExp) e).getEsq(), "/", ((ADivisaoExp) e).getDir(), nivel);
        if (e instanceof ADivisaoIntExp) {
            ADivisaoIntExp d = (ADivisaoIntExp) e;
            return "divisaoInteira(" + exp(d.getEsq(), nivel) + ", " + exp(d.getDir(), nivel) + ")";
        }
        if (e instanceof ARestoExp) {
            ARestoExp r = (ARestoExp) e;
            return "resto(" + exp(r.getEsq(), nivel) + ", " + exp(r.getDir(), nivel) + ")";
        }
        if (e instanceof APotenciaExp) {
            APotenciaExp p = (APotenciaExp) e;
            return "java.lang.Math.pow(" + exp(p.getEsq(), nivel) + ", " + exp(p.getDir(), nivel) + ")";
        }

        // operadores unarios e parenteses
        if (e instanceof ANegacaoExp)    return "(!" + exp(((ANegacaoExp) e).getExp(), nivel) + ")";
        if (e instanceof ANegativoExp)   return "(-" + exp(((ANegativoExp) e).getExp(), nivel) + ")";
        if (e instanceof AParentesisExp) return exp(((AParentesisExp) e).getExp(), nivel);

        // literais
        if (e instanceof ANumeralIntExp)  return literalInteiro(((ANumeralIntExp) e).getNumeralInt().getText());
        if (e instanceof ANumeralRealExp) return ((ANumeralRealExp) e).getNumeralReal().getText().replace(',', '.');
        if (e instanceof ABoolVExp)       return "true";
        if (e instanceof ABoolFExp)       return "false";

        // nomes
        if (e instanceof AIdExp)      return buscar(((AIdExp) e).getId().getText()).java;
        if (e instanceof AIdConstExp) return buscar(((AIdConstExp) e).getIdConst().getText()).java;

        // construcoes compostas
        if (e instanceof AChamadaExp) return chamada((AChamada) ((AChamadaExp) e).getChamada(), nivel);
        if (e instanceof AGuardaExp)  return guardaTernaria((AGuarda) ((AGuardaExp) e).getGuarda(), nivel);
        if (e instanceof ABlocoExpExp) return blocoLambda(e, nivel);

        throw new IllegalStateException("Expressao nao suportada: " + e.getClass().getSimpleName());
    }

    /** Remove o par de parenteses mais externo, se ele envolver a expressao inteira. */
    private static String semParenteses(String s) {
        if (s.length() < 2 || s.charAt(0) != '(' || s.charAt(s.length() - 1) != ')') return s;
        int profundidade = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') profundidade++;
            else if (c == ')') profundidade--;
            if (profundidade == 0 && i < s.length() - 1) return s; // o '(' inicial fecha antes do fim
        }
        return s.substring(1, s.length() - 1);
    }

    private String bin(PExp esq, String op, PExp dir, int nivel) {
        return "(" + exp(esq, nivel) + " " + op + " " + exp(dir, nivel) + ")";
    }

    private static String literalInteiro(String texto) {
        if (texto.startsWith("0b")) return new BigInteger(texto.substring(2), 2).toString() + ".0";
        return texto + ".0";
    }

    private String chamada(AChamada c, int nivel) {
        Nome alvo = buscar(c.getIdFuncao().getText());
        StringBuilder sb = new StringBuilder();
        sb.append(alvo.java).append(alvo.funcaoGlobal ? "(" : ".aplicar(");
        List<PArg> args = c.getArg();
        for (int i = 0; i < args.size(); i++) {
            if (i > 0) sb.append(", ");
            PArg a = args.get(i);
            if (a instanceof AExpArg) {
                sb.append(semParenteses(exp(((AExpArg) a).getExp(), nivel)));
            } else {
                // funcao passada como argumento
                Nome f = buscar(((AIdFuncaoArg) a).getIdFuncao().getText());
                sb.append(f.funcaoGlobal ? nomeClasse + "::" + f.java : f.java);
            }
        }
        return sb.append(')').toString();
    }

    private String guardaTernaria(AGuarda g, int nivel) {
        StringBuilder sb = new StringBuilder();
        int abertos = 0;
        for (PClausula pc : g.getClausula()) {
            AClausula c = (AClausula) pc;
            sb.append("(").append(exp(c.getCondicao(), nivel)).append(" ? ")
              .append(exp(c.getRetorno(), nivel)).append(" : ");
            abertos++;
        }
        sb.append(exp(g.getSenao(), nivel));
        for (int i = 0; i < abertos; i++) sb.append(')');
        return sb.toString();
    }

    /** Bloco dentro de uma expressao: lambda sem parametros executada imediatamente. */
    private String blocoLambda(PExp e, int nivel) {
        Tipo t = semantico.tipoDe(e);
        boolean ehBool = t.equals(Tipo.BOOLEANO);
        StringBuilder corpo = new StringBuilder();
        gerarRetorno(e, corpo, nivel + 1);
        return "((" + (ehBool ? "java.util.function.BooleanSupplier" : "java.util.function.DoubleSupplier") + ") () -> {\n"
                + corpo + indent(nivel) + "})." + (ehBool ? "getAsBoolean()" : "getAsDouble()");
    }

    // ================================================================ nomes

    private Nome buscar(String nomeQuinas) {
        for (Map<String, Nome> escopo : escopos) {   // do mais interno para o mais externo
            Nome n = escopo.get(nomeQuinas);
            if (n != null) return n;
        }
        throw new IllegalStateException("Nome nao encontrado na geracao: " + nomeQuinas);
    }

    /** Escolhe um nome Java unico no metodo atual para um parametro ou constante. */
    private String declararLocal(String nomeQuinas) {
        String base = RESERVADAS.contains(nomeQuinas) ? nomeQuinas + "_" : nomeQuinas;
        String nome = base;
        int n = 2;
        while (nomesDoMetodo.contains(nome) || nome.equals(nomeClasse)) nome = base + "_" + n++;
        nomesDoMetodo.add(nome);
        return nome;
    }

    // ================================================================ tipos

    private String tipoJava(Tipo t) {
        if (t.equals(Tipo.BOOLEANO)) return "boolean";
        if (t.equals(Tipo.NUMERO)) return "double";
        // nome legivel: Funcao_<retorno>_<parametros>, ex.: numero [numero | numero] -> Funcao_N_NN
        StringBuilder nb = new StringBuilder("Funcao_").append(codigo(t.getRetorno())).append('_');
        for (Tipo p : t.getParametros()) nb.append(codigo(p));
        String nome = nb.toString();
        if (!interfaces.containsKey(nome)) {
            // registra antes as interfaces dos parametros (ordem de leitura mais natural)
            for (Tipo p : t.getParametros()) tipoJava(p);
            interfaces.put(nome, t);
        }
        return nome;
    }

    /**
     * Codifica um tipo em parte de um identificador: N, B ou, para funcoes
     * aninhadas, F<ret>_<params>_ (ex.: numero [numero] -> FN_N_), sem ambiguidade.
     */
    private static String codigo(Tipo t) {
        if (t.equals(Tipo.BOOLEANO)) return "B";
        if (t.equals(Tipo.NUMERO)) return "N";
        StringBuilder sb = new StringBuilder("F").append(codigo(t.getRetorno())).append('_');
        for (Tipo p : t.getParametros()) sb.append(codigo(p));
        return sb.append('_').toString();
    }

    private static String indent(int nivel) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nivel; i++) sb.append(IND);
        return sb.toString();
    }
}
