package jaxon.cli;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Help
{
	public static void print(String version)
	{
		System.out.println("Jaxon " + version);
		System.out.println("Usage: jaxon <command> [arguments]");
		System.out.println();

		System.out.println("Project Management");
		System.out.println("  new <name> [targets and libraries]  Create a project from its parent folder");
		System.out.println("  build [target]                      Build all configured targets or one named target");
		System.out.println("  build <file.java> [--target <target>]  Compile one file for the host or a desktop target");
		System.out.println("  build <profile> <sources...>        Build explicit source paths");
		System.out.println("  build --analyze                     Show binary sizes for each built target");
		System.out.println("  run [arguments...]                  Build and run the project with these arguments");
		System.out.println("  run <file.java> [arguments...]      Run one file outside a project");
		System.out.println("  sjc <options and sources>           Run the compiler directly");
		System.out.println("  toolchain list                      Show SDK locations");
		System.out.println("  toolchain check <toolchain>         Check the toolchain");
		System.out.println("  toolchain set <toolchain> <folder>  Save the absolute SDK path");
		System.out.println("  Targets: windows-x86, windows-amd64, windows-arm64, linux-x86, linux-amd64, linux-arm64, macos-arm64, macos-amd64, wasm32, wasm64, gba, nds, switch, 3ds, vita, psp, n64, gamecube, wii, wiiu, ps1, ps2, baremetal-x86, baremetal-amd64, atmega");
		System.out.println("  Example: jaxon new MyApp windows-amd64 mac-arm64 mac-amd64 json");
		System.out.println("  Browser: jaxon new MyApp html");
		System.out.println();

		System.out.println("Packages");
		System.out.println("  search <query>                      Find packages by name");
		System.out.println("  info <package>                      Show the latest release, source and dependencies");
		System.out.println("  add <lib>                           Add or refresh a library in jaxon.yaml");
		System.out.println("  remove <lib>                        Remove a direct dependency from jaxon.yaml");
		System.out.println("  outdated [-y]                       Check libraries and SDKs. Use -y to update without asking");
		System.out.println("  publish                             Show how to publish a package");
		System.out.println();

		System.out.println("Jaxon Management");
		System.out.println("  install                             Install Jaxon, its PATH entry and IntelliJ SDK");
		System.out.println("    system-path                       Add Jaxon to PATH");
		System.out.println("    jdk                               Install the IntelliJ SDK");
		System.out.println("    api <token>                       Save a GitHub API token");
		System.out.println();

		System.out.println("  uninstall                           Remove Jaxon, PATH entry, SDK and saved token");
		System.out.println("    system-path                       Remove Jaxon's PATH entry");
		System.out.println("    jdk                               Remove the IntelliJ SDK");
		System.out.println("    api                               Remove the saved token");
		System.out.println();

		System.out.println("  upgrade [local | remote]            Install this copy or the latest GitHub release on PATH");
		System.out.println("  version                             Print the Jaxon version");
		System.out.println("  help                                Print this help");
	}
}
