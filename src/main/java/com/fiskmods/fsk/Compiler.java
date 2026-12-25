package com.fiskmods.fsk;

import com.fiskmods.fsk.insn.BracketInsnNode;
import com.fiskmods.fsk.insn.ConstInsnNode;
import com.fiskmods.fsk.insn.InsnFunction;
import com.fiskmods.fsk.insn.InsnNode;
import com.fiskmods.fsk.insn.Instruction;
import com.fiskmods.fsk.insn.StringInsnNode;
import com.fiskmods.fsk.insn.VarInsnNode;
import java.util.LinkedList;
import java.util.List;
import java.util.Stack;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Compiler {
   private static final Pattern VAR_ = Pattern.compile("^(\\{(.+?)})");
   private static final Pattern CONST_ = Pattern.compile("^((?:\\d*\\.\\d+|\\d+)(?:'|)).*");
   private static final Pattern STRING_ = Pattern.compile("^(\"(.*?)\")");
   private static final Pattern FUNC_;
   private final List<String> lookup = new LinkedList<>();
   private final List<InsnNode> instructions = new LinkedList<>();
   private final LinkedList<InsnNode> lineInsn = new LinkedList<>();
   private ScriptScanner scanner;
   private int bracketIndex = -1;
   private int interp;
   private final Stack<Compiler.Func> currFunc = new Stack<>();

   private Compiler() {
   }

   public static Script compile(String script) throws CompilerException {
      return new Compiler().compileScript(script);
   }

   private Script compileScript(String script) throws CompilerException {
      this.scanner = new ScriptScanner(script);
      this.checkBrackets(script);

      for (String line : script.split("\n")) {
         int i = line.indexOf(59);
         if (i > -1) {
            this.scanner.scan(line.substring(i).length()).advance();
            line = line.substring(0, i);
         }

         i = this.instructions.size();
         this.lineInsn.clear();
         this.compileLine(line);
         if (this.interp == 1) {
            this.scanner.backtrack();
            this.unexpectedToken("'->'");
         }

         this.interp = 0;
         if (i != this.instructions.size()) {
            if (!this.lineInsn.getLast().isValue(-1)) {
               this.scanner.backtrack();
               this.unexpectedToken("value (ending token invalid)");
            }

            this.addInstruction(Instruction.NL);
         }

         this.scanner.scan(1).advance();
      }

      Reconstructor.reconstruct(this.instructions);
      return new Script(this.instructions, this.lookup);
   }

   private void checkBrackets(String script) throws CompilerException {
      int balance = 0;
      int line = 1;

      for (int i = 0; i < script.length(); i++) {
         if (script.charAt(i) == '\n') {
            line++;
         } else if (script.charAt(i) == '(') {
            balance++;
         } else if (script.charAt(i) == ')') {
            if (--balance < 0) {
               break;
            }
         }
      }

      if (balance > 0) {
         throw new CompilerException(String.format("Unbalanced brackets: missing %s closing ')' on line %s", balance, line));
      } else if (balance < 0) {
         throw new CompilerException(String.format("Unbalanced brackets: missing %s opening '(' on line %s", -balance, line));
      }
   }

   private void compileLine(String line) throws CompilerException {
      int balance = 0;

      int start;
      while ((start = line.indexOf(40)) > -1) {
         this.compileSection(line.substring(0, start));
         line = line.substring(start);

         for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '(') {
               balance++;
            } else if (line.charAt(i) == ')') {
               if (--balance == 0) {
                  int j = ++this.bracketIndex;
                  this.scanner.scan(1);
                  this.addInstruction(new BracketInsnNode(Instruction.BST, j));
                  this.scanner.advance();
                  this.compileLine(line.substring(1, i));
                  this.scanner.scan(1);
                  if (!this.lineInsn.getLast().isValue(-1)) {
                     this.unexpectedToken("value");
                  }

                  this.addInstruction(new BracketInsnNode(Instruction.BND, j));
                  this.scanner.advance();
                  if (!this.currFunc.isEmpty() && j == this.currFunc.peek().index) {
                     if (this.currFunc.peek().args > 1) {
                        this.scanner.backtrack();
                        this.incorrectArgs();
                     }

                     this.currFunc.pop();
                  }

                  line = line.substring(i + 1);
                  break;
               }
            }
         }
      }

      this.compileSection(line);
   }

   private void compileSection(String line) throws CompilerException {
      int i = 0;

      while (i < line.length()) {
         String s = line.substring(i);
         int j = i;
         if ((i += this.compileVar(s)) - j == 0
            && (i += this.compileConst(s)) - j == 0
            && (i += this.compileString(s)) - j == 0
            && (i += this.compileFunc(s)) - j == 0
            && (i += this.compileKeyword(s, "false", Instruction.ZRO)) - j == 0
            && (i += this.compileKeyword(s, "true", Instruction.ONE)) - j == 0
            && (i += this.compileKeyword(s, "&&", Instruction.AND)) - j == 0
            && (i += this.compileKeyword(s, "||", Instruction.OR)) - j == 0
            && (i += this.compileKeyword(s, "==", Instruction.EQS)) - j == 0
            && (i += this.compileKeyword(s, "!=", Instruction.NEQ)) - j == 0
            && (i += this.compileKeyword(s, "<=", Instruction.LEQ)) - j == 0
            && (i += this.compileKeyword(s, ">=", Instruction.GEQ)) - j == 0
            && (i += this.compileKeyword(s, "pi", Instruction.PI)) - j == 0
            && (i += this.compileInterpTo(s, "->", Instruction.TO)) - j == 0
            && (i += this.compileInterpTo(s, "-'>", Instruction.RTO)) - j == 0
            && (i += this.compileOut(s)) - j == 0) {
            char c = line.charAt(i);
            this.scanner.scan(1);
            if (c == '=') {
               if (this.lineInsn.size() > 1 && !this.lineInsn.get(1).instruction.isOperator()) {
                  this.illegalToken();
               }

               this.addInstruction(Instruction.EQ);
            } else if (c == '@') {
               if (this.lineInsn.size() > 1) {
                  this.illegalToken();
               }

               this.addInstruction(Instruction.AT);
               this.interp = 1;
            } else if (c == '\'') {
               if (this.lineInsn.size() > 1 && !this.lineInsn.getLast().isValue(-1) && this.lineInsn.getLast().instruction != Instruction.DEG) {
                  this.illegalToken();
               }

               this.addInstruction(Instruction.DEG);
            } else if (c == '!') {
               Instruction last;
               if (this.lineInsn.size() > 1
                  && !(last = this.lineInsn.getLast().instruction).isOperator()
                  && last != Instruction.NOT
                  && last != Instruction.EQ
                  && last != Instruction.TO
                  && last != Instruction.RTO) {
                  this.illegalToken();
               }

               this.addInstruction(Instruction.NOT);
            } else if (c == ',') {
               if (this.lineInsn.size() > 1 && !this.lineInsn.getLast().isValue(-1)
                  || this.currFunc.isEmpty() && this.lineInsn.getFirst().instruction != Instruction.OUT) {
                  this.illegalToken();
               }

               if (!this.currFunc.isEmpty() && --this.currFunc.peek().args <= 0) {
                  this.incorrectArgs();
               }

               this.addInstruction(Instruction.ARG);
            } else if (c == 'e') {
               this.addInstruction(Instruction.E);
            } else if (c == '+') {
               this.addInstruction(Instruction.ADD);
            } else if (c == '-') {
               this.addInstruction(Instruction.SUB);
            } else if (c == '*') {
               this.addInstruction(Instruction.MUL);
            } else if (c == '/') {
               this.addInstruction(Instruction.DIV);
            } else if (c == '^') {
               this.addInstruction(Instruction.POW);
            } else if (c == '%') {
               this.addInstruction(Instruction.MOD);
            } else if (c == '<') {
               this.addInstruction(Instruction.LT);
            } else if (c == '>') {
               this.addInstruction(Instruction.GT);
            } else if (c != ' ' && c != '\t' && c != '\r') {
               for (int var7 = 0; var7 < s.length(); var7++) {
                  if (var7 + 1 >= s.length() || !s.substring(var7, var7 + 1).matches("\\w")) {
                     this.scanner.scan(var7);
                     throw new CompilerException(String.format("Unknown token '%s' at ", s.substring(0, var7 + 1)) + this.scanner.fullTrace());
                  }
               }

               throw new CompilerException(String.format("Unknown token '%s' at ", c) + this.scanner.fullTrace());
            }

            this.scanner.advance();
            i++;
         }
      }
   }

   private int compileMatch(Matcher m, Compiler.MatcherConsumer c) throws CompilerException {
      if (m.find()) {
         int i = m.group(1).length();
         this.scanner.scan(i);
         c.accept(m);
         this.scanner.advance();
         return i;
      } else {
         return 0;
      }
   }

   private int compileKeyword(String s, String keyword, Instruction insn, Compiler.ExceptionRunnable r) throws CompilerException {
      if (s.startsWith(keyword)) {
         int i = keyword.length();
         this.scanner.scan(i);
         r.run();
         this.addInstruction(insn);
         this.scanner.advance();
         return i;
      } else {
         return 0;
      }
   }

   private int compileKeyword(String s, String keyword, Instruction insn) throws CompilerException {
      return this.compileKeyword(s, keyword, insn, () -> {
      });
   }

   private int compileVar(String s) throws CompilerException {
      return this.compileMatch(VAR_.matcher(s), m -> {
         String s1 = m.group(2);
         int i;
         if ((i = this.lookup.indexOf(s1)) < 0) {
            i = this.lookup.size();
            this.lookup.add(s1);
         }

         this.addInstruction(new VarInsnNode(i));
      });
   }

   private int compileConst(String s) throws CompilerException {
      return this.compileMatch(CONST_.matcher(s), m -> {
         String s1 = m.group(1);
         double d;
         if (s1.endsWith("'")) {
            d = Math.toRadians(Double.parseDouble(s1.substring(0, s1.length() - 1)));
         } else {
            d = Double.parseDouble(s1);
         }

         if (d == 0.0) {
            this.addInstruction(Instruction.ZRO);
         } else if (d == 1.0) {
            this.addInstruction(Instruction.ONE);
         } else {
            this.addInstruction(new ConstInsnNode(d));
         }
      });
   }

   private int compileString(String s) throws CompilerException {
      return this.compileMatch(STRING_.matcher(s), m -> {
         if (this.lineInsn.isEmpty() || this.lineInsn.getLast().instruction != Instruction.OUT) {
            this.illegalToken();
         }

         this.addInstruction(new StringInsnNode(m.group(2)));
      });
   }

   private int compileFunc(String s) throws CompilerException {
      return this.compileMatch(FUNC_.matcher(s), m -> {
         Instruction insn = Instruction.FUNCTIONS.get(m.group(1));
         this.addInstruction(insn);
         InsnFunction f;
         if (insn.isFunction() && (f = insn.function()).argNum > 1) {
            this.currFunc.push(new Compiler.Func(insn, this.bracketIndex + 1, f.argNum));
         }
      });
   }

   private int compileInterpTo(String s, String keyword, Instruction insn) throws CompilerException {
      return this.compileKeyword(
         s,
         keyword,
         insn,
         () -> {
            if (this.interp != 1
               || this.scanner.script.substring(0, this.scanner.index()).chars().reduce(0, (res, t) -> res + (t == 40 ? 1 : (t == 41 ? -1 : 0))) > 0) {
               this.illegalToken();
            } else if (!this.lineInsn.getLast().isValue(-1)) {
               this.unexpectedToken("value");
            }

            this.interp = 2;
         }
      );
   }

   private int compileOut(String s) throws CompilerException {
      return this.compileKeyword(s, "out", Instruction.OUT, () -> {
         if (!this.lineInsn.isEmpty()) {
            this.illegalToken();
         }
      });
   }

   private void unexpectedToken(String expected) throws CompilerException {
      throw new CompilerException(
         String.format("Unexpected token '%s' at %s: expected ", this.scanner.currScan(), this.scanner.address()) + expected + this.scanner.trace()
      );
   }

   private void illegalToken() throws CompilerException {
      throw new CompilerException(String.format("Illegal token '%s' at %s", this.scanner.currScan(), this.scanner.address()) + this.scanner.trace());
   }

   private void incorrectArgs() throws CompilerException {
      throw new CompilerException(
         String.format("Incorrect number of arguments for function '%s' at %s: expected ", this.currFunc.peek().instruction, this.scanner.address())
            + this.currFunc.peek().expectedArgs
            + this.scanner.trace()
      );
   }

   private void addInstruction(InsnNode node) throws CompilerException {
      if (node.instruction != Instruction.VAR && node.instruction != Instruction.OUT && this.lineInsn.isEmpty()) {
         this.unexpectedToken("variable or statement");
      } else if (this.lineInsn.size() == 1) {
         if (this.lineInsn.getFirst().instruction == Instruction.OUT) {
            if (node.instruction != Instruction.STR) {
               this.unexpectedToken("string");
            }
         } else if (node.instruction != Instruction.EQ && node.instruction != Instruction.AT && !node.instruction.isOperator()) {
            this.unexpectedToken("assignment");
         }
      } else if (this.lineInsn.size() == 2) {
         if (this.lineInsn.getFirst().instruction == Instruction.OUT) {
            if (node.instruction != Instruction.BST) {
               this.unexpectedToken("'('");
            }
         } else if (node.instruction != Instruction.EQ
            && this.lineInsn.getLast().instruction != Instruction.EQ
            && this.lineInsn.getLast().instruction != Instruction.AT) {
            this.unexpectedToken("assignment");
         } else if (this.lineInsn.getLast().instruction == Instruction.AT && node.instruction != Instruction.SUB && !node.isValue(1)) {
            this.unexpectedToken("value");
         }
      } else if (node.instruction != Instruction.BST && this.lineInsn.size() > 1 && this.lineInsn.getLast().instruction.isFunction(f -> f.argNum > 1)) {
         if (this.lineInsn.getLast().isValue(1)) {
            this.incorrectArgs();
         }

         this.unexpectedToken("'('");
      } else if (node.instruction != Instruction.SUB && node.instruction.isOperator() && !this.lineInsn.getLast().isValue(-1)) {
         this.unexpectedToken("value");
      }

      this.instructions.add(node);
      this.lineInsn.add(node);
   }

   private void addInstruction(Instruction insn) throws CompilerException {
      this.addInstruction(new InsnNode(insn));
   }

   static {
      StringJoiner s = new StringJoiner("|");
      Instruction.FUNCTION_NAMES.forEach(s::add);
      FUNC_ = Pattern.compile("^(" + s + ")(?:\\W|\\d|$).*");
   }

   private interface ExceptionRunnable {
      void run() throws CompilerException;
   }

   private static class Func {
      private final Instruction instruction;
      private final int index;
      private final int expectedArgs;
      private int args;

      public Func(Instruction instruction, int index, int args) {
         this.instruction = instruction;
         this.index = index;
         this.args = this.expectedArgs = args;
      }
   }

   private interface MatcherConsumer {
      void accept(Matcher var1) throws CompilerException;
   }
}
