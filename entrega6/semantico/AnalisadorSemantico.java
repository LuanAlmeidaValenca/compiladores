package semantico;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import quinas.analysis.DepthFirstAdapter;
import quinas.node.*;

/**
 * Analisador semântico da linguagem Quinas.
 *
 * Percorre a AST (gerada pelo SableCC na etapa 4) em profundidade, sobrescrevendo
 * apenas os métodos inXXX / outXXX do DepthFirstAdapter, como recomendado no
 * exemplo da disciplina. Ao sair de cada nó de expressão o seu tipo já foi
 * calculado e fica guardado no mapa {@link #tipos}, de forma que o nó pai só
 * precisa consultar os tipos dos filhos (atributo sintetizado).
 *
 * Regras de escopo adotadas
 * -------------------------
 *  nível 0  global ............ todas as funções do programa
 *  nível 1  função ............ parâmetros (valores e funções) da função
 *  nível 2+ bloco [ ... ] ...... constantes declaradas no bloco (blocos podem
 *                                se aninhar, cada um abre um novo escopo)
 *
 *  - Funções são inseridas numa primeira passada sobre o programa, antes de
 *    qualquer corpo ser analisado. Assim uma função pode chamar a si mesma
 *    (recursão) ou outra declarada mais abaixo no arquivo.
 *  - Constantes seguem a regra "declaração antes do uso": só ficam visíveis
 *    depois de sua própria declaração (não podem ser usadas na própria
 *    expressão de inicialização).
 *  - Dentro de um mesmo escopo não pode haver dois nomes iguais. Em escopos
 *    diferentes vale a regra do aninhamento mais próximo (a declaração mais
 *    interna oculta a externa), o que gera apenas um aviso.
 */
public class AnalisadorSemantico extends DepthFirstAdapter {

    // ------------------------------------------------------------ diagnósticos

    private static final class Diagnostico {
        final int linha, coluna, ordem;
        final String mensagem;
        Diagnostico(int linha, int coluna, int ordem, String mensagem) {
            this.linha = linha; this.coluna = coluna; this.ordem = ordem; this.mensagem = mensagem;
        }
        @Override public String toString() {
            return (linha > 0 ? "[linha " + linha + ", coluna " + coluna + "] " : "") + mensagem;
        }
    }

    private static final Comparator<Diagnostico> POR_POSICAO = new Comparator<Diagnostico>() {
        @Override public int compare(Diagnostico a, Diagnostico b) {
            if (a.linha != b.linha) return Integer.compare(a.linha, b.linha);
            if (a.coluna != b.coluna) return Integer.compare(a.coluna, b.coluna);
            return Integer.compare(a.ordem, b.ordem);
        }
    };

    // ------------------------------------------------------------------ estado

    private final PrintStream out;
    private final boolean mostrarTabela;
    private final TabelaSimbolos tabela;
    private final Map<Node, Tipo> tipos = new HashMap<Node, Tipo>();
    private final List<Diagnostico> erros = new ArrayList<Diagnostico>();
    private final List<Diagnostico> avisos = new ArrayList<Diagnostico>();
    private int contadorDiagnosticos = 0;
    private int contadorBlocos = 0;

    public AnalisadorSemantico(PrintStream out, boolean mostrarTabela, boolean verboso) {
        this.out = out;
        this.mostrarTabela = mostrarTabela;
        this.tabela = new TabelaSimbolos(out, verboso);
    }

    public int getQuantidadeErros() { return erros.size(); }
    public int getQuantidadeAvisos() { return avisos.size(); }

    // ============================================================== programa

    @Override
    public void inAPrograma(APrograma node) {
        tabela.abrirEscopo("global");

        // 1ª passada: insere todas as funções no escopo global
        List<ADecFuncao> pontosEntrada = new ArrayList<ADecFuncao>();
        for (PDecFuncao d : node.getDecFuncao()) {
            ADecFuncao f = (ADecFuncao) d;
            declararFuncao(f);
            if (f.getPontoEntrada() != null) pontosEntrada.add(f);
        }

        // regras do ponto de entrada (++)
        if (pontosEntrada.isEmpty()) {
            erro(null, "O programa nao possui funcao de entrada: marque exatamente uma funcao com '++'.");
        }
        for (int i = 1; i < pontosEntrada.size(); i++) {
            ADecFuncao f = pontosEntrada.get(i);
            erro(f.getIdFuncao(), "Mais de uma funcao de entrada (++): '" + f.getIdFuncao().getText()
                    + "' (a funcao de entrada ja eh '" + pontosEntrada.get(0).getIdFuncao().getText() + "').");
        }
        for (ADecFuncao f : pontosEntrada) {
            if (!f.getParametro().isEmpty()) {
                erro(f.getIdFuncao(), "A funcao de entrada '" + f.getIdFuncao().getText()
                        + "' nao pode receber parametros.");
            }
        }

        if (mostrarTabela) tabela.imprimir("escopo global (apos declarar as funcoes)");
    }

    @Override
    public void outAPrograma(APrograma node) {
        tabela.fecharEscopo();
    }

    private void declararFuncao(ADecFuncao f) {
        TIdFuncao id = f.getIdFuncao();
        Simbolo s = new Simbolo(id.getText(), Simbolo.Categoria.FUNCAO, tipoDaFuncao(f),
                id.getLine(), id.getPos(), f.getPontoEntrada() != null);
        Simbolo existente = tabela.inserir(s);
        if (existente != null) {
            erro(id, "Funcao '" + id.getText() + "' ja foi declarada na linha " + existente.getLinha() + ".");
        }
    }

    // ================================================================ funções

    @Override
    public void inADecFuncao(ADecFuncao node) {
        tabela.abrirEscopo("funcao " + node.getIdFuncao().getText());
        for (PParametro p : node.getParametro()) {
            declararParametro(p);
        }
    }

    @Override
    public void outADecFuncao(ADecFuncao node) {
        Tipo esperado = converter(node.getTipo());
        Tipo corpo = tipo(node.getExp());
        if (!corpo.ehErro() && !corpo.equals(esperado)) {
            erro(node.getIdFuncao(), "A funcao '" + node.getIdFuncao().getText() + "' deve retornar "
                    + esperado + ", mas o corpo da funcao eh do tipo " + corpo + ".");
        }
        if (mostrarTabela) tabela.imprimir("antes de fechar o escopo da " + tabela.nomeEscopoAtual(), 1);
        tabela.fecharEscopo();
    }

    private void declararParametro(PParametro p) {
        Simbolo s;
        Token id;
        if (p instanceof ATipoIdParametro) {
            ATipoIdParametro par = (ATipoIdParametro) p;
            id = par.getId();
            s = new Simbolo(id.getText(), Simbolo.Categoria.PARAMETRO, converter(par.getTipo()),
                    id.getLine(), id.getPos());
        } else {
            AAssinatura a = (AAssinatura) ((AAssinaturaParametro) p).getAssinatura();
            id = a.getIdFuncao();
            s = new Simbolo(id.getText(), Simbolo.Categoria.PARAMETRO_FUNCAO, tipoDaAssinatura(a),
                    id.getLine(), id.getPos());
        }

        Simbolo externo = tabela.verificar(id.getText());
        Simbolo existente = tabela.inserir(s);
        if (existente != null) {
            erro(id, "Parametro '" + id.getText() + "' declarado mais de uma vez na mesma funcao.");
        } else if (externo != null) {
            aviso(id, "O parametro '" + id.getText() + "' oculta '" + externo.getNome() + "' ("
                    + externo.getCategoria() + " declarada na linha " + externo.getLinha() + ").");
        }
    }

    // ============================================== blocos e constantes

    @Override
    public void inABlocoExp(ABlocoExp node) {
        contadorBlocos++;
        Token t = primeiroToken(node);
        tabela.abrirEscopo("bloco #" + contadorBlocos + (t != null ? " (linha " + t.getLine() + ")" : ""));
    }

    @Override
    public void outADecCons(ADecCons node) {
        TIdConst id = node.getIdConst();
        Tipo declarado = converter(node.getTipo());
        Tipo valor = tipo(node.getExp());
        if (!valor.ehErro() && !valor.equals(declarado)) {
            erro(id, "A constante '" + id.getText() + "' foi declarada como " + declarado
                    + ", mas recebe uma expressao do tipo " + valor + ".");
        }

        // só depois de analisar a expressão a constante passa a existir
        Simbolo externo = tabela.verificar(id.getText());
        Simbolo s = new Simbolo(id.getText(), Simbolo.Categoria.CONSTANTE, declarado, id.getLine(), id.getPos());
        Simbolo existente = tabela.inserir(s);
        if (existente != null) {
            erro(id, "Constante '" + id.getText() + "' ja foi declarada neste bloco (linha "
                    + existente.getLinha() + ").");
        } else if (externo != null) {
            aviso(id, "A constante '" + id.getText() + "' oculta '" + externo.getNome() + "' ("
                    + externo.getCategoria() + " declarada na linha " + externo.getLinha() + ").");
        }
    }

    @Override
    public void outABlocoExp(ABlocoExp node) {
        definir(node, tipo(node.getExp()));
        if (mostrarTabela) tabela.imprimir("antes de fechar o escopo do " + tabela.nomeEscopoAtual(), 1);
        tabela.fecharEscopo();
    }

    // ============================================== expressões: literais e nomes

    @Override public void outANumeralIntExp(ANumeralIntExp node) { definir(node, Tipo.NUMERO); }
    @Override public void outANumeralRealExp(ANumeralRealExp node) { definir(node, Tipo.NUMERO); }
    @Override public void outABoolVExp(ABoolVExp node) { definir(node, Tipo.BOOLEANO); }
    @Override public void outABoolFExp(ABoolFExp node) { definir(node, Tipo.BOOLEANO); }

    @Override
    public void outAIdExp(AIdExp node) {
        TId id = node.getId();
        Simbolo s = tabela.verificar(id.getText());
        if (s == null) {
            erro(id, "Identificador '" + id.getText() + "' nao declarado (nao eh parametro da funcao).");
            definir(node, Tipo.ERRO);
        } else if (s.getCategoria() == Simbolo.Categoria.PARAMETRO_FUNCAO
                || s.getCategoria() == Simbolo.Categoria.FUNCAO) {
            erro(id, "'" + id.getText() + "' eh uma funcao e nao pode ser usada como valor.");
            definir(node, Tipo.ERRO);
        } else {
            definir(node, s.getTipo());
        }
    }

    @Override
    public void outAIdConstExp(AIdConstExp node) {
        TIdConst id = node.getIdConst();
        Simbolo s = tabela.verificar(id.getText());
        if (s == null) {
            erro(id, "Constante '" + id.getText() + "' nao declarada (ou usada antes de sua declaracao).");
            definir(node, Tipo.ERRO);
        } else {
            definir(node, s.getTipo());
        }
    }

    @Override public void outAParentesisExp(AParentesisExp node) { definir(node, tipo(node.getExp())); }
    @Override public void outABlocoExpExp(ABlocoExpExp node) { definir(node, tipo(node.getBlocoExp())); }
    @Override public void outAChamadaExp(AChamadaExp node) { definir(node, tipo(node.getChamada())); }
    @Override public void outAGuardaExp(AGuardaExp node) { definir(node, tipo(node.getGuarda())); }

    // ============================================== expressões: operadores

    @Override public void outASomaExp(ASomaExp n) { aritmetica(n, n.getEsq(), n.getDir(), "+"); }
    @Override public void outASubtracaoExp(ASubtracaoExp n) { aritmetica(n, n.getEsq(), n.getDir(), "-"); }
    @Override public void outAMultiplicacaoExp(AMultiplicacaoExp n) { aritmetica(n, n.getEsq(), n.getDir(), "."); }
    @Override public void outAPotenciaExp(APotenciaExp n) { aritmetica(n, n.getEsq(), n.getDir(), "´"); }

    @Override public void outADivisaoExp(ADivisaoExp n) {
        aritmetica(n, n.getEsq(), n.getDir(), "/");
        verificarDivisaoPorZero(n.getDir(), "/");
    }
    @Override public void outADivisaoIntExp(ADivisaoIntExp n) {
        aritmetica(n, n.getEsq(), n.getDir(), "//");
        verificarDivisaoPorZero(n.getDir(), "//");
    }
    @Override public void outARestoExp(ARestoExp n) {
        aritmetica(n, n.getEsq(), n.getDir(), "\\");
        verificarDivisaoPorZero(n.getDir(), "\\");
    }

    @Override public void outAMenorExp(AMenorExp n) { relacional(n, n.getEsq(), n.getDir(), "<<"); }
    @Override public void outAMaiorExp(AMaiorExp n) { relacional(n, n.getEsq(), n.getDir(), ">>"); }

    @Override public void outAOuExp(AOuExp n) { logica(n, n.getEsq(), n.getDir(), "v"); }
    @Override public void outAEExp(AEExp n) { logica(n, n.getEsq(), n.getDir(), "^"); }

    @Override
    public void outAIgualdadeExp(AIgualdadeExp n) {
        Tipo e = tipo(n.getEsq()), d = tipo(n.getDir());
        if (!e.ehErro() && !d.ehErro() && !e.equals(d)) {
            erro(n.getEsq(), "Operador '==' compara valores de tipos diferentes: " + e + " e " + d + ".");
        }
        definir(n, Tipo.BOOLEANO);
    }

    @Override
    public void outANegacaoExp(ANegacaoExp n) {
        exigir(n.getExp(), Tipo.BOOLEANO, "Operando do operador '¬'");
        definir(n, Tipo.BOOLEANO);
    }

    @Override
    public void outANegativoExp(ANegativoExp n) {
        exigir(n.getExp(), Tipo.NUMERO, "Operando do operador '-' (negativo)");
        definir(n, Tipo.NUMERO);
    }

    private void aritmetica(Node n, PExp esq, PExp dir, String op) {
        exigir(esq, Tipo.NUMERO, "Operando esquerdo de '" + op + "'");
        exigir(dir, Tipo.NUMERO, "Operando direito de '" + op + "'");
        definir(n, Tipo.NUMERO);
    }

    private void relacional(Node n, PExp esq, PExp dir, String op) {
        exigir(esq, Tipo.NUMERO, "Operando esquerdo de '" + op + "'");
        exigir(dir, Tipo.NUMERO, "Operando direito de '" + op + "'");
        definir(n, Tipo.BOOLEANO);
    }

    private void logica(Node n, PExp esq, PExp dir, String op) {
        exigir(esq, Tipo.BOOLEANO, "Operando esquerdo de '" + op + "'");
        exigir(dir, Tipo.BOOLEANO, "Operando direito de '" + op + "'");
        definir(n, Tipo.BOOLEANO);
    }

    private void verificarDivisaoPorZero(PExp divisor, String op) {
        String texto = null;
        if (divisor instanceof ANumeralIntExp) texto = ((ANumeralIntExp) divisor).getNumeralInt().getText();
        else if (divisor instanceof ANumeralRealExp) texto = ((ANumeralRealExp) divisor).getNumeralReal().getText();
        if (texto == null) return;
        if (texto.startsWith("0b")) texto = texto.substring(2);
        if (texto.replace("0", "").replace(",", "").isEmpty()) {
            aviso(divisor, "Divisao por zero no operador '" + op + "'.");
        }
    }

    // ============================================================ guardas

    @Override
    public void outAGuarda(AGuarda node) {
        Tipo resultado = tipo(node.getSenao());

        for (PClausula pc : node.getClausula()) {
            AClausula c = (AClausula) pc;
            exigir(c.getCondicao(), Tipo.BOOLEANO, "A condicao da guarda");
            Tipo r = tipo(c.getRetorno());
            if (resultado.ehErro()) {
                resultado = r;
            } else if (!r.ehErro() && !r.equals(resultado)) {
                erro(c.getRetorno(), "Os resultados da guarda devem ter o mesmo tipo: esta clausula retorna "
                        + r + ", mas a guarda retorna " + resultado + ".");
            }
        }
        definir(node, resultado);
    }

    // ===================================================== chamadas de função

    @Override
    public void outAExpArg(AExpArg node) { definir(node, tipo(node.getExp())); }

    @Override
    public void outAIdFuncaoArg(AIdFuncaoArg node) {
        TIdFuncao id = node.getIdFuncao();
        Simbolo s = tabela.verificar(id.getText());
        if (s == null) {
            erro(id, "Funcao '" + id.getText() + "' nao declarada.");
            definir(node, Tipo.ERRO);
        } else {
            definir(node, s.getTipo());
        }
    }

    @Override
    public void outAChamada(AChamada node) {
        TIdFuncao id = node.getIdFuncao();
        String nome = id.getText();
        Simbolo s = tabela.verificar(nome);

        if (s == null) {
            erro(id, "Funcao '" + nome + "' nao declarada.");
            definir(node, Tipo.ERRO);
            return;
        }
        if (!s.getTipo().ehFuncao()) {
            erro(id, "'" + nome + "' nao eh uma funcao e nao pode ser chamada.");
            definir(node, Tipo.ERRO);
            return;
        }

        Tipo f = s.getTipo();
        List<Tipo> esperados = f.getParametros();
        List<PArg> args = node.getArg();

        if (esperados.size() != args.size()) {
            erro(id, "A função '" + nome + "' espera " + esperados.size() + " argumento(s), mas recebeu "
                    + args.size() + ".");
        }

        int n = Math.min(esperados.size(), args.size());
        for (int i = 0; i < n; i++) {
            Tipo esperado = esperados.get(i);
            PArg arg = args.get(i);
            Tipo recebido = tipo(arg);
            if (recebido.ehErro()) continue;

            String qual = "Argumento " + (i + 1) + " da chamada de '" + nome + "'";
            if (esperado.ehFuncao() && !(arg instanceof AIdFuncaoArg)) {
                erro(arg, qual + ": esperava uma funçao do tipo " + esperado
                        + ", mas recebeu uma expressao do tipo " + recebido + ".");
            } else if (!esperado.ehFuncao() && arg instanceof AIdFuncaoArg) {
                erro(arg, qual + ": esperava um valor do tipo " + esperado + ", mas recebeu a funcao '"
                        + ((AIdFuncaoArg) arg).getIdFuncao().getText() + "' sem chama-la.");
            } else if (!esperado.equals(recebido)) {
                erro(arg, qual + ": esperava " + esperado + ", mas recebeu " + recebido + ".");
            }
        }

        definir(node, f.getRetorno());
    }

    // ================================================================ tipos

    public static Tipo converter(PTipo t) {
        return (t instanceof ABooleanoTipo) ? Tipo.BOOLEANO : Tipo.NUMERO;
    }

    public static Tipo tipoDaFuncao(ADecFuncao f) {
        List<Tipo> params = new ArrayList<Tipo>();
        for (PParametro p : f.getParametro()) {
            if (p instanceof ATipoIdParametro) {
                params.add(converter(((ATipoIdParametro) p).getTipo()));
            } else {
                params.add(tipoDaAssinatura((AAssinatura) ((AAssinaturaParametro) p).getAssinatura()));
            }
        }
        return Tipo.funcao(converter(f.getTipo()), params);
    }

    public static Tipo tipoDaAssinatura(AAssinatura a) {
        List<Tipo> params = new ArrayList<Tipo>();
        for (PParametroAssinatura p : a.getParametroAssinatura()) {
            if (p instanceof ATipoParametroAssinatura) {
                params.add(converter(((ATipoParametroAssinatura) p).getTipo()));
            } else {
                params.add(tipoDaAssinatura((AAssinatura) ((AAssinaturaParametroAssinatura) p).getAssinatura()));
            }
        }
        return Tipo.funcao(converter(a.getTipo()), params);
    }

    private void definir(Node n, Tipo t) { tipos.put(n, t); }

    /** Tipo calculado para um no da AST (usado pelo gerador de codigo). */
    public Tipo tipoDe(Node n) { return tipo(n); }

    private Tipo tipo(Node n) {
        Tipo t = tipos.get(n);
        return t == null ? Tipo.ERRO : t;
    }

    private void exigir(PExp exp, Tipo esperado, String descricao) {
        Tipo t = tipo(exp);
        if (!t.ehErro() && !t.equals(esperado)) {
            erro(exp, descricao + " deve ser do tipo " + esperado + ", mas eh do tipo " + t + ".");
        }
    }

    // ======================================================= diagnósticos

    private void erro(Node onde, String msg) { erros.add(diagnostico(onde, msg)); }
    private void aviso(Node onde, String msg) { avisos.add(diagnostico(onde, msg)); }

    private Diagnostico diagnostico(Node onde, String msg) {
        Token t = onde == null ? null : primeiroToken(onde);
        int ordem = contadorDiagnosticos++;
        return t == null ? new Diagnostico(0, 0, ordem, msg) : new Diagnostico(t.getLine(), t.getPos(), ordem, msg);
    }

    /** Primeiro token (posição no fonte) de um nó; sobe para o pai se o nó não tiver tokens. */
    private static Token primeiroToken(Node n) {
        for (Node atual = n; atual != null; atual = atual.parent()) {
            final Token[] achado = { null };
            atual.apply(new DepthFirstAdapter() {
                @Override public void defaultCase(Node x) {
                    if (achado[0] == null && x instanceof Token && !(x instanceof EOF)) achado[0] = (Token) x;
                }
            });
            if (achado[0] != null) return achado[0];
        }
        return null;
    }

    /** Imprime o relatório final de avisos e erros. */
    public void imprimirRelatorio() {
        Collections.sort(avisos, POR_POSICAO);
        Collections.sort(erros, POR_POSICAO);
        for (Diagnostico d : avisos) out.println("[AVISO SEMANTICO] " + d);
        for (Diagnostico d : erros) out.println("[ERRO SEMANTICO] " + d);
    }
}
