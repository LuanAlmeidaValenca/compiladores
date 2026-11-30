import quinas.lexer.*;
import quinas.parser.*;
import quinas.node.*;
import quinas.analysis.*;
import semantico.AnalisadorSemantico;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class Main {
    public static void main(String[] args) {
        String caminhoArquivo = null;
        boolean mostrarAST = false;   // -ast : imprime a árvore sintática abstrata
        boolean verboso = false;      // -v   : mostra cada operação na tabela de símbolos
        boolean silencioso = false;   // -q   : não imprime os estados da tabela de símbolos

        for (String a : args) {
            if (a.equals("-ast")) mostrarAST = true;
            else if (a.equals("-v")) verboso = true;
            else if (a.equals("-q")) silencioso = true;
            else caminhoArquivo = a;
        }

        if (caminhoArquivo == null) {
            System.out.println("Uso: java Main [-ast] [-v] [-q] <caminho_para_arquivo.qui>");
            System.out.println("  -ast  imprime a arvore sintatica abstrata");
            System.out.println("  -v    mostra cada operacao (inserir/verificar/remover) na tabela de simbolos");
            System.out.println("  -q    mostra apenas o resultado (sem os estados da tabela de simbolos)");
            return;
        }

        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(out);
        System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));

        try {
            InputStreamReader isr = new InputStreamReader(
                new FileInputStream(caminhoArquivo),
                StandardCharsets.UTF_8
            );
            PushbackReader pbr = new PushbackReader(new BufferedReader(isr), 1024);

            // ignora o BOM (marca de ordem de bytes) que alguns editores gravam no início do UTF-8
            int primeiro = pbr.read();
            if (primeiro != -1 && primeiro != '﻿') pbr.unread(primeiro);

            Lexer lexer = new Lexer(pbr);
            Parser parser = new Parser(lexer);

            System.out.println("=== Inicio da Analise Sintatica ===");
            Start arvore = parser.parse();
            System.out.println("=== Analise Sintatica Concluida com Sucesso ===\n");

            if (mostrarAST) {
                System.out.println("=== Arvore Sintatica Abstrata (AST) ===");
                arvore.apply(new ImpressorAST());
                System.out.println();
            }

            System.out.println("=== Inicio da Analise Semantica ===");
            AnalisadorSemantico semantico = new AnalisadorSemantico(out, !silencioso, verboso);
            arvore.apply(semantico);
            semantico.imprimirRelatorio();

            int erros = semantico.getQuantidadeErros();
            int avisos = semantico.getQuantidadeAvisos();
            if (erros == 0) {
                System.out.println("=== Analise Semantica Concluida com Sucesso ("
                        + avisos + " aviso(s)) ===");
            } else {
                System.out.println("=== Analise Semantica Concluida com " + erros + " erro(s) e "
                        + avisos + " aviso(s) ===");
                System.exit(1);
            }

        } catch (LexerException e) {
            System.err.println("\n[ERRO LEXICO]: " + e.getMessage());
            System.exit(1);
        } catch (ParserException e) {
            System.err.println("\n[ERRO SINTATICO]: " + e.getMessage());
            System.exit(1);
        } catch (IOException e) {
            System.err.println("\n[ERRO DE LEITURA]: Não foi possível ler o arquivo: " + e.getMessage());
            System.exit(1);
        }
    }

    // Percorre a AST inteira e imprime cada nó indentado
    static class ImpressorAST extends DepthFirstAdapter {
        private int nivel = 0;

        private void imprimirIndentacao() {
            for (int i = 0; i < nivel; i++) {
                System.out.print("  ");
            }
        }

        @Override
        public void defaultIn(Node node) {
            imprimirIndentacao();
            System.out.println(node.getClass().getSimpleName());
            nivel++;
        }

        @Override
        public void defaultOut(Node node) {
            nivel--;
        }

        @Override
        public void defaultCase(Node node) {
            if (node instanceof Token && !(node instanceof EOF)) {
                Token token = (Token) node;
                imprimirIndentacao();
                System.out.println(token.getClass().getSimpleName() + ": \"" + token.getText() + "\"");
            }
        }
    }
}
