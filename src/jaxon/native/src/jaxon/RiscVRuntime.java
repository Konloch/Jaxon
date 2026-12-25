package jaxon;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class RiscVRuntime
{
	@Embed("src/jaxon/runtime/riscv/rte/SoftFloat.java")
	static byte[] source;
}
