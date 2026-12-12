package sjc.backend;

public interface ImageReferences
{
	//SJC addresses of pointer-sized image references requiring relocation by the loader.
	int[] getImageReferenceAddresses();

	//Distance from a method object's original code bytes to its executable mapping.
	int getMethodExecutionBias();
}
