// Codigo Java gerado automaticamente pelo compilador Quinas (grupo 2)
// a partir do arquivo: alta_ordem.qui

public class AltaOrdem {

    // ---- tipos de funcao usados em parametros (funcoes de alta ordem)
    // numero [numero]
    interface Funcao_N_N { double aplicar(double a1); }

    // numero [numero [numero]]
    interface Funcao_N_FN_N_ { double aplicar(Funcao_N_N a1); }

    // ---- funcoes do programa

    // Fatorial : numero [numero]
    static double Fatorial(final double nn) {
        if (nn < 2.0) {
            return 1.0;
        } else {
            return nn * Fatorial(nn - 1.0);
        }
    }

    // Quadrado : numero [numero]
    static double Quadrado(final double xx) {
        return java.lang.Math.pow(xx, 2.0);
    }

    // Somar : numero [numero | numero]
    static double Somar(final double aa, final double bb) {
        return aa + bb;
    }

    // AplicaEmTres : numero [numero [numero]]
    static double AplicaEmTres(final Funcao_N_N Op) {
        return Op.aplicar(3.0);
    }

    // Repassa : numero [numero [numero [numero]] | numero [numero]]
    static double Repassa(final Funcao_N_FN_N_ Aplicador, final Funcao_N_N Op) {
        return Aplicador.aplicar(Op);
    }

    // Reservadas : numero [numero | numero]
    static double Reservadas(final double int_, final double for_) {
        return int_ - for_;
    }

    // Misto : numero [numero]
    static double Misto(final double xx) {
        return ((xx > 0.0) ? xx : (-xx)) + ((java.util.function.DoubleSupplier) () -> {
            final double METADE = xx / 2.0;
            return METADE * 2.0;
        }).getAsDouble();
    }

    // ++ Principal : booleano []
    static boolean Principal() {
        final double FAT = Fatorial(5.0);
        final double NOVE = Repassa(AltaOrdem::AplicaEmTres, AltaOrdem::Quadrado);
        final double RESTO = resto(17.0, 5.0);
        final double DIVINT = divisaoInteira(17.0, 5.0);
        final double MISTO = Misto(-4.0);
        final double RES = Reservadas(10.0, 4.0);
        final boolean TUDOCERTO = (((((FAT == 120.0) && (NOVE == 9.0)) && (RESTO == 2.0)) && (DIVINT == 3.0)) && (MISTO == 0.0)) && (RES == 6.0);
        return TUDOCERTO && (Somar(3.0, 2.5) == 5.5);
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
