package jaxon;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class MicroSources
{
	@Embed("community-projects/libraries/stdlib-micro/src/java/lang/Object.java")
	static byte[] objectSource;

	@Embed("community-projects/libraries/stdlib-micro/src/java/lang/String.java")
	static byte[] stringSource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/SArray.java")
	static byte[] sArraySource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/SClassDesc.java")
	static byte[] sClassDescSource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/SIntfDesc.java")
	static byte[] sIntfDescSource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/SIntfMap.java")
	static byte[] sIntfMapSource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/SMthdBlock.java")
	static byte[] sMthdBlockSource;

	@Embed("community-projects/libraries/stdlib-micro/src/rte/DynamicRuntime.java")
	static byte[] dynamicRuntimeSource;

	@Embed("community-projects/libraries/stdlib-micro/src/java/lang/Override.java")
	static byte[] overrideSource;

	@Embed("community-projects/libraries/stdlib-micro/src/java/lang/STRUCT.java")
	static byte[] structSource;
}
