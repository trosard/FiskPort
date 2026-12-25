package com.fiskmods.fsk;

public class ScriptScanner {
   public final String script;
   private int scanIndex;
   private int scanLength;

   public ScriptScanner(String script) {
      this.script = script;
   }

   public ScriptScanner scan(int length) {
      this.scanLength = length;
      return this;
   }

   public void advance() {
      this.scanIndex = this.scanIndex + this.scanLength;
   }

   public void backtrack() {
      this.scanIndex = this.scanIndex - this.scanLength;
   }

   public int index() {
      return this.scanIndex;
   }

   public String address() {
      String s = this.script.substring(0, this.scanIndex);

      int line;
      int i;
      for (line = 1; (i = s.indexOf(10)) != -1; line++) {
         s = s.substring(i + 1);
      }

      return String.format("line %s, column %s", line, s.length() + 1);
   }

   public String trace() {
      String s = this.script;
      int index = this.scanIndex;
      int i;
      if ((i = s.indexOf(10, index)) > -1) {
         s = s.substring(0, i);
      }

      if ((i = s.lastIndexOf(10)) > -1) {
         s = s.substring(i + 1);
         index -= i + 1;
      }

      int start = Math.max(index - 64, 0);
      String s1 = s.substring(start, Math.min(index + 64, s.length()));
      String s2 = "";
      i = 0;

      for (s2 = s2 + "\n"; i < 64 - index + start; s2 = s2 + " ") {
         i++;
      }

      i = 0;

      for (s2 = s2 + s1 + "\n"; i < 64; s2 = s2 + " ") {
         i++;
      }

      return s2 + "^";
   }

   public String fullTrace() {
      return this.address() + this.trace();
   }

   public String currScan() {
      return this.script.substring(this.scanIndex, this.scanIndex + this.scanLength);
   }
}
