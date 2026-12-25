package com.fiskmods.fsk;

import com.fiskmods.fsk.insn.BracketInsnNode;
import com.fiskmods.fsk.insn.ConstInsnNode;
import com.fiskmods.fsk.insn.InsnFunction;
import com.fiskmods.fsk.insn.InsnNode;
import com.fiskmods.fsk.insn.Instruction;
import com.fiskmods.fsk.insn.StringInsnNode;
import com.fiskmods.fsk.insn.VarInsnNode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

public class Script {
   final List<String> lookup;
   private final String[] varNames;
   public final Var[] vars;
   private Runnable assembledScript = () -> {
   };
   private BiConsumer<String, double[]> outputChannel = (t, u) -> {
   };

   public Script(List<InsnNode> instructions, List<String> lookup) {
      this.lookup = lookup;
      this.varNames = lookup.toArray(new String[0]);
      this.vars = new Var[this.varNames.length];

      for (int i = 0; i < this.vars.length; i++) {
         this.vars[i] = new Var(this.varNames[i], i, 0.0);
      }

      List<InsnNode> list = instructions;

      for (int i = 0; i < list.size(); i++) {
         if (list.get(i).instruction == Instruction.NL) {
            List<InsnNode> line = list.subList(0, i);
            list = list.subList(i + 1, list.size());
            this.assembleLine(line);
            i = 0;
         }
      }
   }

   public Var assign(String s, double defVal) {
      int i = this.lookup.indexOf(s);
      if (i > -1) {
         this.vars[i].accept(defVal);
         return this.vars[i];
      } else {
         return null;
      }
   }

   public Script run() {
      this.assembledScript.run();
      return this;
   }

   public Script addListener(BiConsumer<String, double[]> listener) {
      this.outputChannel = this.outputChannel.andThen(listener);
      return this;
   }

   public Script print() {
      for (int i = 0; i < this.vars.length; i++) {
         System.out.println(this.varNames[i] + ": " + this.vars[i].getAsDouble());
      }

      return this;
   }

   private void append(Runnable r) {
      Runnable r0 = this.assembledScript;
      this.assembledScript = () -> {
         r0.run();
         r.run();
      };
   }

   private void assembleLine(List<InsnNode> instructions) {
      List<Object> assembly = new ArrayList<>();
      if (instructions.size() > 2 && instructions.get(0).instruction == Instruction.OUT && instructions.get(1) instanceof StringInsnNode) {
         List<InsnNode> list = new ArrayList<>(instructions.subList(2, instructions.size()));
         list.add(0, instructions.get(0));
         this.assembleBody(assembly, list);
         assembly.add(0, ((StringInsnNode)instructions.get(1)).value);
      } else {
         this.assembleBody(assembly, instructions);
      }

      if (assembly.size() == 3 && assembly.get(1) == Instruction.EQ) {
         DoubleConsumer l = (DoubleConsumer)assembly.get(0);
         DoubleSupplier r = (DoubleSupplier)assembly.get(2);
         this.append(() -> l.accept(r.getAsDouble()));
      } else if (assembly.size() == 5 && assembly.get(1) == Instruction.AT && (assembly.get(3) == Instruction.TO || assembly.get(3) == Instruction.RTO)) {
         Var l = (Var)assembly.get(0);
         DoubleSupplier r = (DoubleSupplier)assembly.get(4);
         DoubleSupplier delta = (DoubleSupplier)assembly.get(2);
         if (assembly.get(3) == Instruction.RTO) {
            this.append(() -> l.accept(FskMath.interpolateRot(l.getAsDouble(), r.getAsDouble(), delta.getAsDouble())));
         } else {
            this.append(() -> l.accept(FskMath.interpolate(l.getAsDouble(), r.getAsDouble(), delta.getAsDouble())));
         }
      } else if (assembly.size() == 2 && assembly.get(0) instanceof String && assembly.get(1) instanceof Script.DoubleArray) {
         String channel = (String)assembly.get(0);
         Script.DoubleArray array = (Script.DoubleArray)assembly.get(1);
         this.append(() -> this.outputChannel.accept(channel, array.get()));
      }
   }

   private void assembleBody(List<Object> assembly, List<InsnNode> insnList) {
      InsnNode prev = null;
      boolean neg = false;

      for (int i = 0; i < insnList.size(); i++) {
         InsnNode node = insnList.get(i);
         Instruction insn = node.instruction;
         if (node.instruction == Instruction.NEG) {
            neg = true;
            prev = node;
         } else if (node.instruction.isFunction(f -> f.argNum > 1)) {
            assembly.add(node.instruction);
            prev = node;
         } else {
            if (node.instruction.isFunction()) {
               assembly.add(node.instruction);
               assembly.add(neg);
            } else if (node.instruction == Instruction.DEG) {
               assembly.add(Instruction.MUL);
               assembly.add(new Script.Const(Math.toRadians(1.0)));
            } else if (node instanceof VarInsnNode) {
               Var var = this.vars[((VarInsnNode)node).var];
               if (neg) {
                  var = var.invert();
               }

               assembly.add(var);
            } else if (node instanceof ConstInsnNode) {
               assembly.add(new Script.Const(((ConstInsnNode)node).value));
            } else if (node.instruction.isValue()) {
               if (neg) {
                  assembly.add(new Script.Const(-insn.value()));
               } else {
                  assembly.add(new Script.Const(insn.value()));
               }
            } else if (node.instruction == Instruction.BST && node instanceof BracketInsnNode) {
               int index = ((BracketInsnNode)node).index;
               int end = -1;

               for (int j = i + 1; j < insnList.size(); j++) {
                  node = insnList.get(j);
                  if (node.instruction == Instruction.BND && node instanceof BracketInsnNode && ((BracketInsnNode)node).index == index) {
                     end = j;
                     break;
                  }
               }

               if (end > -1) {
                  List<Object> subAssembly = new ArrayList<>();
                  InsnFunction f = null;
                  this.assembleBody(subAssembly, insnList.subList(i + 1, end));
                  if (prev != null
                     && (
                        prev.instruction == Instruction.OUT
                           || prev.instruction.isFunction() && (f = prev.instruction.function()).argNum > 1 && subAssembly.size() > 1
                     )
                     && (subAssembly.size() & 1) == 1) {
                     Script.DoubleArray array = this.compileArray(subAssembly);
                     subAssembly.clear();
                     if (f != null) {
                        if (array.isConstant()) {
                           subAssembly.add(new Script.Const(f.apply(array.get())));
                        } else {
                           InsnFunction func = f;
                           subAssembly.add((DoubleSupplier)() -> func.apply(array.get()));
                        }
                     } else {
                        subAssembly.add(array);
                     }

                     assembly.remove(assembly.size() - 1);
                  }

                  if (neg) {
                     assembly.add(new Script.Const(-1.0));
                     assembly.add(Instruction.MUL);
                  }

                  assembly.addAll(subAssembly);
                  i = end;
               }
            } else if (node.instruction != Instruction.STR) {
               assembly.add(node.instruction);
            }

            prev = node;
            neg = false;
         }
      }

      for (int ix = assembly.size() - 1; ix >= 0; ix--) {
         Object obj = assembly.get(ix);
         Instruction insn;
         InsnFunction fx;
         if (obj instanceof Instruction && (insn = (Instruction)obj).isFunction() && (fx = insn.function()).argNum == 1) {
            final InsnFunction func = fx;
            neg = (Boolean)assembly.get(ix + 1);
            assembly.remove(ix + 1);
            Object next = assembly.get(ix + 1);
            if (next instanceof Script.Const) {
               assembly.set(ix, new Script.Const((double)(neg ? -1 : 1) * func.apply(((Script.Const)next).value)));
            } else if (neg) {
               assembly.set(ix, (DoubleSupplier)() -> -func.apply(((DoubleSupplier)next).getAsDouble()));
            } else {
               assembly.set(ix, (DoubleSupplier)() -> func.apply(((DoubleSupplier)next).getAsDouble()));
            }

            assembly.remove(ix + 1);
         }
      }

      for (List<?> list : Instruction.OP_ORDER) {
         for (int ixx = 0; ixx < assembly.size(); ixx++) {
            Object obj = assembly.get(ixx);
            if (list.contains(obj)) {
               Object r = assembly.get(ixx + 1);
               if (obj == Instruction.NOT) {
                  assembly.remove(ixx);
                  if (r instanceof Script.Const) {
                     assembly.set(ixx, new Script.Const(((Script.Const)r).value == 1.0 ? 0.0 : 1.0));
                  } else {
                     assembly.set(ixx, (DoubleSupplier)() -> ((DoubleSupplier)r).getAsDouble() == 1.0 ? 0.0 : 1.0);
                  }
               } else {
                  DoubleBinaryOperator op = ((Instruction)obj).operator();
                  Object l = assembly.get(ixx - 1);
                  assembly.remove(ixx - 1);
                  assembly.remove(ixx);
                  if (l instanceof Script.Const && r instanceof Script.Const) {
                     assembly.set(--ixx, new Script.Const(op.applyAsDouble(((Script.Const)l).value, ((Script.Const)r).value)));
                  } else {
                     assembly.set(--ixx, (DoubleSupplier)() -> op.applyAsDouble(((DoubleSupplier)l).getAsDouble(), ((DoubleSupplier)r).getAsDouble()));
                  }
               }
            }
         }
      }
   }

   private Script.DoubleArray compileArray(List<Object> subAssembly) {
      List<Object> args = new ArrayList<>();
      boolean consts = true;

      for (int j = 0; j < subAssembly.size(); j += 2) {
         Object obj = subAssembly.get(j);
         if (!(obj instanceof Script.Const)) {
            consts = false;
         }

         args.add(obj);
      }

      if (consts) {
         double[] array = args.stream().mapToDouble(t -> ((Script.Const)t).value).toArray();
         return new Script.DoubleArray(() -> array, true);
      } else {
         DoubleSupplier[] args1 = args.toArray(new DoubleSupplier[0]);
         double[] array = new double[args1.length];
         return new Script.DoubleArray(() -> {
            for (int j = 0; j < array.length; j++) {
               array[j] = args1[j].getAsDouble();
            }

            return array;
         }, false);
      }
   }

   private static class Const implements DoubleSupplier {
      private final double value;

      private Const(double value) {
         this.value = value;
      }

      @Override
      public double getAsDouble() {
         return this.value;
      }

      @Override
      public String toString() {
         return String.format("Const[%s]", this.value);
      }
   }

   private static class DoubleArray {
      private final Supplier<double[]> value;
      private final boolean constant;

      private DoubleArray(Supplier<double[]> value, boolean constant) {
         this.value = value;
         this.constant = constant;
      }

      public double[] get() {
         return this.value.get();
      }

      public boolean isConstant() {
         return this.constant;
      }

      @Override
      public String toString() {
         return String.format("DoubleArray[%s]", this.value);
      }
   }
}
