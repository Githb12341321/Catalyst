param(
    [Parameter(Mandatory=$true)][string]$ExePath,
    [Parameter(Mandatory=$true)][string]$IcoPath
)

$code = @"
using System;
using System.IO;
using System.Runtime.InteropServices;

public static class Win32IconEmbedder {
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    public static extern IntPtr BeginUpdateResource(string pFileName, bool bDeleteExistingResources);

    [DllImport("kernel32.dll", SetLastError = true)]
    public static extern bool UpdateResource(IntPtr hUpdate, IntPtr lpType, IntPtr lpName, ushort wLanguage, byte[] lpData, uint cbData);

    [DllImport("kernel32.dll", SetLastError = true)]
    public static extern bool EndUpdateResource(IntPtr hUpdate, bool fDiscard);

    public static void Embed(string exePath, string icoPath) {
        byte[] ico = File.ReadAllBytes(icoPath);
        if (ico.Length < 6) throw new Exception("Invalid ICO file");
        ushort count = BitConverter.ToUInt16(ico, 4);
        if (count == 0) throw new Exception("Empty ICO");

        IntPtr hUpdate = BeginUpdateResource(exePath, false);
        if (hUpdate == IntPtr.Zero) throw new Exception("BeginUpdateResource failed: " + Marshal.GetLastWin32Error());

        using (var groupStream = new MemoryStream())
        using (var bw = new BinaryWriter(groupStream)) {
            bw.Write((ushort)0); // reserved
            bw.Write((ushort)1); // RT_ICON
            bw.Write(count);

            for (int i = 0; i < count; i++) {
                int off = 6 + i * 16;
                byte w = ico[off + 0];
                byte h = ico[off + 1];
                byte colors = ico[off + 2];
                byte res = ico[off + 3];
                ushort planes = BitConverter.ToUInt16(ico, off + 4);
                ushort bpp = BitConverter.ToUInt16(ico, off + 6);
                uint bytesInRes = BitConverter.ToUInt32(ico, off + 8);
                uint imgOffset = BitConverter.ToUInt32(ico, off + 12);

                byte[] imgData = new byte[bytesInRes];
                Buffer.BlockCopy(ico, (int)imgOffset, imgData, 0, (int)bytesInRes);

                ushort iconId = (ushort)(i + 1);
                if (!UpdateResource(hUpdate, (IntPtr)3, (IntPtr)iconId, 0, imgData, bytesInRes)) {
                    EndUpdateResource(hUpdate, true);
                    throw new Exception("UpdateResource RT_ICON failed: " + Marshal.GetLastWin32Error());
                }

                bw.Write(w);
                bw.Write(h);
                bw.Write(colors);
                bw.Write(res);
                bw.Write(planes);
                bw.Write(bpp);
                bw.Write(bytesInRes);
                bw.Write(iconId);
            }

            bw.Flush();
            byte[] groupBytes = groupStream.ToArray();
            if (!UpdateResource(hUpdate, (IntPtr)14, (IntPtr)1, 0, groupBytes, (uint)groupBytes.Length)) {
                EndUpdateResource(hUpdate, true);
                throw new Exception("UpdateResource RT_GROUP_ICON failed: " + Marshal.GetLastWin32Error());
            }
        }

        if (!EndUpdateResource(hUpdate, false)) {
            throw new Exception("EndUpdateResource failed: " + Marshal.GetLastWin32Error());
        }
    }
}
"@

Add-Type -TypeDefinition $code
[Win32IconEmbedder]::Embed($ExePath, $IcoPath)
Write-Output "Embedded $IcoPath into $ExePath"
