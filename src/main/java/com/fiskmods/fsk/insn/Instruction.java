package com.fiskmods.fsk.insn;

import com.fiskmods.fsk.FskMath;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;

public enum Instruction {
   EQ,
   AT,
   TO,
   RTO,
   NL,
   BST,
   BND,
   ARG,
   OUT,
   VAR,
   CST,
   STR,
   NEG,
   DEG,
   ZRO(0),
   ONE(1),
   PI(Math.PI),
   E(Math.E),
   ADD(Double::sum, true),
   SUB((l, r) -> l - r, true),
   MUL((l, r) -> l * r, true),
   DIV((l, r) -> l / r, true),
   POW(Math::pow, true),
   MOD((l, r) -> l % r, true),
   NOT,
   AND((l, r) -> l == 1.0 && r == 1.0 ? 1.0 : 0.0, true),
   OR((l, r) -> l != 1.0 && r != 1.0 ? 0.0 : 1.0, true),
   EQS((l, r) -> l == r ? 1.0 : 0.0, true),
   NEQ((l, r) -> l != r ? 1.0 : 0.0, true),
   LT((l, r) -> l < r ? 1.0 : 0.0, true),
   GT((l, r) -> l > r ? 1.0 : 0.0, true),
   LEQ((l, r) -> l <= r ? 1.0 : 0.0, true),
   GEQ((l, r) -> l >= r ? 1.0 : 0.0, true),
   SIN(Math::sin),
   COS(Math::cos),
   TAN(Math::tan),
   ASIN(Math::asin),
   ACOS(Math::acos),
   ATAN(Math::atan),
   ABS(t -> Math.abs(t)),
   LOG(Math::log),
   LOG10(Math::log10),
   LOG1P(Math::log1p),
   SQRT(Math::sqrt),
   CBRT(Math::cbrt),
   SIGNUM(t -> Math.signum(t)),
   SINH(Math::sinh),
   COSH(Math::cosh),
   TANH(Math::tanh),
   EXP(Math::exp),
   EXPM1(Math::expm1),
   ROUND(t -> (double)Math.round(t)),
   FLOOR(Math::floor),
   CEIL(Math::ceil),
   CURVE(FskMath::curve),
   WRAPTO180(FskMath::wrapAngleTo180),
   MIN(Math::min),
   MAX(Math::max),
   ATAN2(Math::atan2),
   HYPOT(Math::hypot),
   LOGN(FskMath::logn),
   ROOT(FskMath::root),
   IF(new InsnFunction(3, t -> FskMath.ifElse(t[0], t[1], t[2]))),
   CLAMP(new InsnFunction(3, t -> FskMath.clamp(t[0], t[1], t[2]))),
   ANIMATE(new InsnFunction(3, t -> FskMath.animate(t[0], t[1], t[2]))),
   LERP(new InsnFunction(3, t -> FskMath.interpolate(t[1], t[2], t[0]))),
   ROTLERP(new InsnFunction(3, t -> FskMath.interpolateRot(t[1], t[2], t[0]))),
   ANIMATE2(new InsnFunction(5, t -> FskMath.animate(t[0], t[1], t[2], t[3], t[4])));

   public static final List<?>[] OP_ORDER = new List[]{
      Arrays.asList(POW, NOT),
      Arrays.asList(MUL, DIV, MOD),
      Arrays.asList(ADD, SUB),
      Arrays.asList(EQS, NEQ, LT, GT, LEQ, GEQ),
      Collections.singletonList(AND),
      Collections.singletonList(OR)
   };
   public static final Map<String, Instruction> FUNCTIONS = new HashMap<>();
   public static final List<String> FUNCTION_NAMES = new LinkedList<>();
   public final Instruction.Type type;
   public final Object object;

   private Instruction() {
      this.type = Instruction.Type.SYNTAX;
      this.object = null;
   }

   private Instruction(Number val) {
      this.type = Instruction.Type.VALUE;
      this.object = val;
   }

   private Instruction(DoubleBinaryOperator operation, boolean ignored) {
      this.type = Instruction.Type.OPERATOR;
      this.object = operation;
   }

   private Instruction(InsnFunction func) {
      this.type = Instruction.Type.FUNCTION;
      this.object = func;
   }

   private Instruction(DoubleFunction<Double> func) {
      this(new InsnFunction(func));
   }

   private Instruction(DoubleBinaryOperator func) {
      this(new InsnFunction(func));
   }

   public boolean isValue() {
      return this.type == Instruction.Type.VALUE;
   }

   public boolean isOperator() {
      return this.type == Instruction.Type.OPERATOR;
   }

   public boolean isFunction() {
      return this.type == Instruction.Type.FUNCTION;
   }

   public boolean isFunction(Predicate<InsnFunction> p) {
      return this.isFunction() && p.test(this.function());
   }

   public double value() {
      return ((Number)this.object).doubleValue();
   }

   public DoubleBinaryOperator operator() {
      return (DoubleBinaryOperator)this.object;
   }

   public InsnFunction function() {
      return (InsnFunction)this.object;
   }

   static {
      for (Instruction insn : values()) {
         if (insn.isFunction()) {
            String s = insn.name().toLowerCase(Locale.ROOT);
            FUNCTIONS.put(s, insn);
            FUNCTION_NAMES.add(s);
         }
      }

      FUNCTION_NAMES.sort((o1, o2) -> !o1.startsWith(o2) && !o2.startsWith(o1) ? o1.compareTo(o2) : o2.length() - o1.length());
   }

   private static enum Type {
      SYNTAX,
      VALUE,
      OPERATOR,
      FUNCTION;
   }
}
