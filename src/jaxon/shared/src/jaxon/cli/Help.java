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
		System.out.println("  build <file.java> [--target <target>]  Compile one file for desktop, Android or iOS");
		System.out.println("  build <profile> <sources...>        Build explicit source paths");
		System.out.println("  key new android <file.p12>          Create an Android release keystore");
		System.out.println("  build android-arm64 --release       Sign an APK with the configured release key");
		System.out.println("  build --analyze                     Show binary sizes for each built target");
		System.out.println("  run [arguments...]                  Build and run the project with these arguments");
		System.out.println("  run <file.java> [arguments...]      Run one file outside a project");
		System.out.println("  sjc <options and sources>           Run the compiler directly");
		System.out.println("  toolchain list                      Show SDK locations");
		System.out.println("  toolchain check <toolchain>         Check the toolchain");
		System.out.println("  toolchain set <toolchain> <folder>  Save the absolute SDK path");
		System.out.println("  toolchain prepare <target> <Jaxon3D>  Prepare ps4, xboxone, xboxseries or xbox360");
		System.out.println("  Targets: windows-x86, windows-amd64, windows-arm64, linux-x86, linux-amd64, linux-arm64, linux-riscv64, freebsd-x86, freebsd-amd64, freebsd-arm64, macos-arm64, macos-amd64, android-arm64, ios-arm64, " +
				"wasm32, wasm64, gba, nds, switch, 3ds, vita, psp, n64, gamecube, wii, wiiu, ps1, ps2, ps3, ps4, xbox, xbox360, xboxone, xboxseries, baremetal-x86, baremetal-amd64, baremetal-riscv32, baremetal-riscv64, atmega, esp32-c3, pico2, rp2040");
		System.out.println("  Example: jaxon new MyApp windows-amd64 mac-arm64 mac-amd64 json");
		System.out.println("  iOS: jaxon new MyApp ios-arm64 or jaxon add ios-arm64 (unsigned IPA)");
		System.out.println("  Raspberry Pi Pico: jaxon new Blink rp2040");
		System.out.println("  RISC-V: jaxon new MyBoard esp32-c3 or jaxon new MyPico pico2");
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
