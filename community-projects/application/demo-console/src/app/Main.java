package app;

/**
 * @author Konloch
 * @since 7/18/2024
 */
public class Main
{
	public static void main(String[] args)
	{
		System.out.print(new StringBuilder("Hello world: ").append(args.length));
		
		for(String s : args)
			System.out.println(new StringBuilder("Arg: ").append(s));
	}
}
