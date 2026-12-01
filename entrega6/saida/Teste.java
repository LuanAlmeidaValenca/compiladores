// Codigo Java gerado automaticamente pelo compilador Quinas (grupo 2)
// a partir do arquivo: teste.qui

public class Teste {

    // ---- tipos de funcao usados em parametros (funcoes de alta ordem)
    // numero [numero]
    interface Funcao_N_N { double aplicar(double a1); }

    // numero [numero | numero]
    interface Funcao_N_NN { double aplicar(double a1, double a2); }

    // ---- funcoes do programa

    // EhPotenciaDeDois : booleano [numero]
    static boolean EhPotenciaDeDois(final double valor) {
        if (valor == 1.0) {
            return true;
        } else if (valor < 1.0) {
            return false;
        } else if (resto(valor, 2.0) > 0.0) {
            return false;
        } else {
            return EhPotenciaDeDois(divisaoInteira(valor, 2.0));
        }
    }

    // Dobro : numero [numero]
    static double Dobro(final double xx) {
        return xx * 2.0;
    }

    // Soma : numero [numero | numero]
    static double Soma(final double aa, final double bb) {
        return aa + bb;
    }

    // AplicaDuasVezes : numero [numero [numero] | numero]
    static double AplicaDuasVezes(final Funcao_N_N Op, final double valor) {
        return Op.aplicar(Op.aplicar(valor));
    }

    // Combina : numero [numero [numero | numero] | numero | numero]
    static double Combina(final Funcao_N_NN Op, final double aa, final double bb) {
        return Op.aplicar(aa, bb);
    }

    // Entre : booleano [numero | numero | numero]
    static boolean Entre(final double xx, final double minimo, final double maximo) {
        return (!(xx < minimo)) && (!(xx > maximo));
    }

    // ++ Principal : numero []
    static double Principal() {
        final double BASE = 8.0;
        final double QUAD = AplicaDuasVezes(Teste::Dobro, BASE);
        final boolean OK = EhPotenciaDeDois(QUAD) || Entre(QUAD, 0.0, 100.0);
        if (OK) {
            final double BASE_2 = Combina(Teste::Soma, QUAD, -3.0);
            return (java.lang.Math.pow(BASE_2, 2.0) - divisaoInteira(10.0, 3.0)) + 2.5;
        } else {
            return BASE;
        }
    }

    // ---- operacoes auxiliares da linguagem

    /** Divisao inteira (//): quociente arredondado para baixo. */
    static double divisaoInteira(double a, double b) { return java.lang.Math.floor(a / b); }

    /** Resto (\): coerente com a divisao inteira. */
    static double resto(double a, double b) { return a - b * java.lang.Math.floor(a / b); }

    /** Escreve valores no formato da linguagem (V/F e virgula decimal). */
    static String formatar(boolean v) { return v ? "V" : "F"; }

    static String formatar(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.valueOf(v).replace('.', ',');
    }

    public static void main(String[] args) {
        System.out.println(formatar(Principal()));
    }
}
