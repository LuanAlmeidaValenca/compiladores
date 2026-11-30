package semantico;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Representação dos tipos da linguagem Quinas usada pelo analisador semântico.
 *
 * - numero e booleano são os tipos primitivos;
 * - FUNCAO representa o tipo de uma função: tipo de retorno + lista de tipos dos
 *   parâmetros (que podem ser primitivos ou, recursivamente, outras funções);
 * - ERRO é usado internamente quando uma expressão já gerou erro, para evitar
 *   que o mesmo problema gere uma cascata de mensagens.
 */
public final class Tipo {

    public enum Categoria { NUMERO, BOOLEANO, FUNCAO, ERRO }

    public static final Tipo NUMERO = new Tipo(Categoria.NUMERO, null, Collections.<Tipo>emptyList());
    public static final Tipo BOOLEANO = new Tipo(Categoria.BOOLEANO, null, Collections.<Tipo>emptyList());
    public static final Tipo ERRO = new Tipo(Categoria.ERRO, null, Collections.<Tipo>emptyList());

    private final Categoria categoria;
    private final Tipo retorno;
    private final List<Tipo> parametros;

    private Tipo(Categoria categoria, Tipo retorno, List<Tipo> parametros) {
        this.categoria = categoria;
        this.retorno = retorno;
        this.parametros = parametros;
    }

    public static Tipo funcao(Tipo retorno, List<Tipo> parametros) {
        return new Tipo(Categoria.FUNCAO, retorno,
                Collections.unmodifiableList(new ArrayList<Tipo>(parametros)));
    }

    public Categoria getCategoria() { return categoria; }
    public Tipo getRetorno() { return retorno; }
    public List<Tipo> getParametros() { return parametros; }

    public boolean ehFuncao() { return categoria == Categoria.FUNCAO; }
    public boolean ehErro() { return categoria == Categoria.ERRO; }
    public boolean ehPrimitivo() {
        return categoria == Categoria.NUMERO || categoria == Categoria.BOOLEANO;
    }

    /** Igualdade estrutural: duas funções são compatíveis se têm a mesma assinatura. */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tipo)) return false;
        Tipo t = (Tipo) o;
        if (categoria != t.categoria) return false;
        if (categoria != Categoria.FUNCAO) return true;
        return retorno.equals(t.retorno) && parametros.equals(t.parametros);
    }

    @Override
    public int hashCode() {
        if (categoria != Categoria.FUNCAO) return categoria.hashCode();
        return 31 * retorno.hashCode() + parametros.hashCode();
    }

    /** Escreve o tipo com a mesma notação da linguagem, ex.: numero [numero | booleano] */
    @Override
    public String toString() {
        switch (categoria) {
            case NUMERO: return "numero";
            case BOOLEANO: return "booleano";
            case ERRO: return "<erro>";
            default:
                StringBuilder sb = new StringBuilder();
                sb.append(retorno).append(" [");
                for (int i = 0; i < parametros.size(); i++) {
                    if (i > 0) sb.append(" | ");
                    sb.append(parametros.get(i));
                }
                return sb.append("]").toString();
        }
    }
}
