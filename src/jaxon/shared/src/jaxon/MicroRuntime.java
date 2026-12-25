package jaxon;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class MicroRuntime
{
	static final String PREFIX = "<stdlib-micro>/";
	static final String VERSION = "1.1.5";
	static final Map<String, byte[]> sources = new LinkedHashMap<>();

	static
	{
		sources.put("java/lang/Object.java", MicroSources.objectSource);
		sources.put("java/lang/String.java", MicroSources.stringSource);
		sources.put("rte/SArray.java", MicroSources.sArraySource);
		sources.put("rte/SClassDesc.java", MicroSources.sClassDescSource);
		sources.put("rte/SIntfDesc.java", MicroSources.sIntfDescSource);
		sources.put("rte/SIntfMap.java", MicroSources.sIntfMapSource);
		sources.put("rte/SMthdBlock.java", MicroSources.sMthdBlockSource);
		sources.put("rte/DynamicRuntime.java", MicroSources.dynamicRuntimeSource);
		sources.put("java/lang/Override.java", MicroSources.overrideSource);
		sources.put("java/lang/STRUCT.java", MicroSources.structSource);
	}
}
