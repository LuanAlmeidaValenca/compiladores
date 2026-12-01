package semantico;

/**
 * Entrada (item) da tabela de símbolos.
 *
 * Guarda os atributos vinculados a um nome pela sua declaração: categoria,
 * tipo, escopo (nível de aninhamento) e localização no código-fonte.
 * O campo {@code proximo} encadeia os itens que caem no mesmo bucket da
 * tabela hash (encadeamento separado).
 */
public final class Simbolo {

    public enum Categoria {
        FUNCAO("funcao"),
        PARAMETRO("parametro"),
        PARAMETRO_FUNCAO("parametro-funcao"),
        CONSTANTE("constante");

        private final String descricao;
        Categoria(String descricao) { this.descricao = descricao; }
        @Override public String toString() { return descricao; }
    }

    private final String nome;
    private final Categoria categoria;
    private final Tipo tipo;
    private final int linha;
    private final int coluna;
    private final boolean pontoEntrada;

    // preenchidos pela tabela no momento da inserção
    int nivel;
    String escopo;
    Simbolo proximo;

    public Simbolo(String nome, Categoria categoria, Tipo tipo, int linha, int coluna) {
        this(nome, categoria, tipo, linha, coluna, false);
    }

    public Simbolo(String nome, Categoria categoria, Tipo tipo, int linha, int coluna,
                   boolean pontoEntrada) {
        this.nome = nome;
        this.categoria = categoria;
        this.tipo = tipo;
        this.linha = linha;
        this.coluna = coluna;
        this.pontoEntrada = pontoEntrada;
    }

    public String getNome() { return nome; }
    public Categoria getCategoria() { return categoria; }
    public Tipo getTipo() { return tipo; }
    public int getLinha() { return linha; }
    public int getColuna() { return coluna; }
    public boolean ehPontoEntrada() { return pontoEntrada; }
    public int getNivel() { return nivel; }
    public String getEscopo() { return escopo; }

    /** Representação curta, no estilo dos slides: nome (tipo). */
    public String resumo() {
        return nome + " (" + categoria + ": " + tipo + (pontoEntrada ? ", ++" : "") + ")";
    }

    @Override
    public String toString() {
        return resumo() + " [nivel " + nivel + ", linha " + linha + "]";
    }
}
