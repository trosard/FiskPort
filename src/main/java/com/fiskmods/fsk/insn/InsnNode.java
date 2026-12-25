package com.fiskmods.fsk.insn;

public class InsnNode {
   public final Instruction instruction;

   public InsnNode(Instruction insn) {
      this.instruction = insn;
   }

   public boolean isValue(int dir) {
      return this.instruction.isValue()
         || dir > 0 && (this.instruction.isFunction() || this.instruction == Instruction.NOT)
         || dir < 0 && this.instruction == Instruction.DEG;
   }

   @Override
   public String toString() {
      return this.instruction.toString();
   }
}
