// SPDX-License-Identifier: GPL-3.0-or-later

// DotKt 0.9.37 marks its managed executable as a DLL in the PE header.
// Give ILC a conventional executable entry point. Kotlin owns the application.
internal static class Program
{
    [System.STAThread]
    private static void Main(string[] args) => maru.MainKt.main(args);
}
