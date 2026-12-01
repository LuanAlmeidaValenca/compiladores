package semantico;

import java.io.PrintStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Tabela de símbolos implementada como uma tabela hash com encadeamento
 * separado (slides 8-14) e com suporte a escopos aninhados pela regra do
 * aninhamento mais próximo (slides 22-32):
 *
 * - inserir: coloca o novo item no INÍCIO da lista do bucket. Assim uma
 *   declaração mais interna oculta temporariamente as anteriores de mesmo nome,
 *   sem escrever por cima delas;
 * - verificar: percorre a lista do bucket e devolve o primeiro item com o nome
 *   procurado, ou seja, a declaração inserida mais recentemente;
 * - remover: ao sair de um escopo, remove apenas os itens inseridos nele,
 *   expondo novamente as declarações anteriores (comportamento de pilha).
 *
 * Para saber o que remover ao fechar um escopo, a tabela mantém uma pilha de
 * escopos com a lista de símbolos inseridos em cada um.
 */
public final class TabelaSimbolos {

    /** Tamanho da tabela: número primo, como recomendado nos slides. */
    public static final int SIZE = 211;
    /** Fator multiplicativo α = 16 = 2^4, aplicado com shift. */
    public static final int SHIFT = 4;

    private static final class Escopo {
        final String nome;
        final int nivel;
        final List<Simbolo> simbolos = new ArrayList<Simbolo>();
        Escopo(String nome, int nivel) { this.nome = nome; this.nivel = nivel; }
    }

    private final Simbolo[] buckets = new Simbolo[SIZE];
    private final Deque<Escopo> escopos = new ArrayDeque<Escopo>();
    private final PrintStream log;
    private boolean verboso;

    public TabelaSimbolos(PrintStream log, boolean verboso) {
        this.log = log;
        this.verboso = verboso;
    }

    /** Função de hash dos slides: temp = ((temp << SHIFT) + key[i]) % SIZE. */
    public static int hash(String chave) {
        int temp = 0;
        for (int i = 0; i < chave.length(); i++) {
            temp = ((temp << SHIFT) + chave.charAt(i)) % SIZE;
        }
        return temp;
    }

    // ------------------------------------------------------------------ escopos

    public void abrirEscopo(String nome) {
        Escopo e = new Escopo(nome, escopos.size());
        escopos.push(e);
        if (verboso) log.println("  >> Abrir escopo '" + nome + "' (nivel " + e.nivel + ")");
    }

    /** Fecha o escopo atual removendo todos os símbolos que foram inseridos nele. */
    public void fecharEscopo() {
        Escopo e = escopos.pop();
        // remove na ordem inversa da inserção (pilha)
        for (int i = e.simbolos.size() - 1; i >= 0; i--) {
            remover(e.simbolos.get(i));
        }
        if (verboso) log.println("  << Fechar escopo '" + e.nome + "' (nivel " + e.nivel + ")");
    }

    public int nivelAtual() { return escopos.size() - 1; }

    public String nomeEscopoAtual() { return escopos.isEmpty() ? "-" : escopos.peek().nome; }

    // ----------------------------------------------------------------- operações

    /**
     * Insere o símbolo no escopo atual.
     *
     * @return o símbolo já existente com o mesmo nome NO MESMO escopo (situação de
     *         redeclaração, e nada é inserido), ou {@code null} se a inserção
     *         foi feita.
     */
    public Simbolo inserir(Simbolo s) {
        Simbolo existente = verificarNoEscopoAtual(s.getNome());
        if (existente != null) return existente;

        Escopo atual = escopos.peek();
        s.nivel = atual.nivel;
        s.escopo = atual.nome;

        int indice = hash(s.getNome());
        s.proximo = buckets[indice];   // insere no início da lista do bucket
        buckets[indice] = s;
        atual.simbolos.add(s);

        if (verboso) log.println("     Inserir(" + s.resumo() + ") -> bucket " + indice);
        return null;
    }

    /** Busca a declaração mais recente (mais interna) visível para o nome. */
    public Simbolo verificar(String nome) {
        Simbolo s = buckets[hash(nome)];
        while (s != null && !s.getNome().equals(nome)) s = s.proximo;
        if (verboso) {
            log.println("     Verificar(" + nome + ") -> " + (s == null ? "nao encontrado" : s.resumo()));
        }
        return s;
    }

    /** Busca o nome apenas no escopo atual (usado para detectar redeclarações). */
    public Simbolo verificarNoEscopoAtual(String nome) {
        if (escopos.isEmpty()) return null;
        int nivel = escopos.peek().nivel;
        Simbolo s = buckets[hash(nome)];
        while (s != null) {
            if (s.getNome().equals(nome) && s.nivel == nivel) return s;
            s = s.proximo;
        }
        return null;
    }

    /** Remove exatamente o item informado da lista do seu bucket. */
    private void remover(Simbolo alvo) {
        int indice = hash(alvo.getNome());
        Simbolo anterior = null;
        Simbolo s = buckets[indice];
        while (s != null && s != alvo) {
            anterior = s;
            s = s.proximo;
        }
        if (s == null) return;
        if (anterior == null) buckets[indice] = s.proximo;
        else anterior.proximo = s.proximo;
        s.proximo = null;
        if (verboso) log.println("     Remover(" + alvo.resumo() + ") <- bucket " + indice);
    }

    // ------------------------------------------------------------------ impressão

    /** Imprime todos os buckets ocupados no formato "índice -> item -> item". */
    public void imprimir(String titulo) {
        imprimir(titulo, 0);
    }

    /**
     * Imprime os buckets ocupados, mostrando apenas os itens com nível maior ou
     * igual a {@code nivelMinimo} (ex.: 1 = omite as funções globais, que já
     * foram mostradas, e exibe só parâmetros e constantes locais).
     */
    public void imprimir(String titulo, int nivelMinimo) {
        log.println("  +--- Tabela de simbolos: " + titulo
                + (nivelMinimo > 0 ? " (simbolos de nivel >= " + nivelMinimo + ")" : ""));
        boolean vazia = true;
        for (int i = 0; i < SIZE; i++) {
            boolean temItem = false;
            for (Simbolo s = buckets[i]; s != null; s = s.proximo) {
                if (s.nivel >= nivelMinimo) { temItem = true; break; }
            }
            if (!temItem) continue;
            vazia = false;
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("  | [%3d] ", i));
            for (Simbolo s = buckets[i]; s != null; s = s.proximo) {
                if (s.nivel < nivelMinimo) continue;
                sb.append("-> ").append(s.getNome())
                  .append(" (").append(s.getCategoria()).append(": ").append(s.getTipo())
                  .append(s.ehPontoEntrada() ? ", ++" : "")
                  .append(", nivel ").append(s.nivel).append(") ");
            }
            log.println(sb.toString());
        }
        if (vazia) log.println("  | (vazia)");
        log.println("  +---");
    }
}
