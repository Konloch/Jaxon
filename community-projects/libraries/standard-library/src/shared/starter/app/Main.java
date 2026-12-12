package app;

public class Main
{
	public static void main(String[] args)
	{
		System.out.print("Hello world: " + args.length);
		
		for(String s : args)
			System.out.println("Arg: " + s);
	}
}
