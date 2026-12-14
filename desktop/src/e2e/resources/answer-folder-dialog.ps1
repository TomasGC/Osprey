# Answers the system folder dialog of one process (#188): prints its title and exits 0 once it has closed.
# Exits 1 with the reason when no folder dialog shows in time or it stays open, after closing the dialogs.
param([int]$OwnerId, [string]$Action, [string]$Folder, [int]$WaitMs)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;
public static class Dialogs {
    delegate bool EnumProc(IntPtr h, IntPtr l);
    [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc p, IntPtr l);
    [DllImport("user32.dll")] static extern bool EnumChildWindows(IntPtr h, EnumProc p, IntPtr l);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] static extern int GetClassName(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] static extern int GetDlgCtrlID(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll", CharSet = CharSet.Unicode, EntryPoint = "SendMessageW")]
    public static extern IntPtr SendText(IntPtr h, uint m, IntPtr w, string l);
    [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint m, IntPtr w, IntPtr l);

    static string ClassOf(IntPtr h) { var s = new StringBuilder(64); GetClassName(h, s, 64); return s.ToString(); }

    public static IntPtr[] Of(uint pid) {
        var found = new List<IntPtr>();
        EnumWindows((h, l) => {
            uint owner; GetWindowThreadProcessId(h, out owner);
            if (owner == pid && IsWindowVisible(h) && ClassOf(h) == "#32770") found.Add(h);
            return true;
        }, IntPtr.Zero);
        return found.ToArray();
    }

    public static IntPtr Child(IntPtr dialog, string cls, int id) {
        IntPtr found = IntPtr.Zero;
        EnumChildWindows(dialog, (h, l) => {
            if (IsWindowVisible(h) && ClassOf(h) == cls && GetDlgCtrlID(h) == id) { found = h; return false; }
            return true;
        }, IntPtr.Zero);
        return found;
    }
}
'@

# The folder dialog's own controls: the "Folder:" box, "Select Folder" and "Cancel".
$folderBoxId = 1152
$acceptId = 1
$cancelId = 2
$setText = 0x000C
$click = 0x00F5
$close = 0x0010

function Stop-WithDialogsClosed([string]$reason) {
    foreach ($open in [Dialogs]::Of($OwnerId)) {
        [void][Dialogs]::PostMessage($open, $close, [IntPtr]::Zero, [IntPtr]::Zero)
    }
    Write-Output $reason
    exit 1
}

trap { Stop-WithDialogsClosed "the dialog script failed: $_" }

$dialog = [IntPtr]::Zero
$deadline = [DateTime]::UtcNow.AddMilliseconds($WaitMs)
while ($dialog -eq [IntPtr]::Zero -and [DateTime]::UtcNow -lt $deadline) {
    foreach ($open in [Dialogs]::Of($OwnerId)) {
        $box = [Dialogs]::Child($open, 'Edit', $folderBoxId)
        $accept = [Dialogs]::Child($open, 'Button', $acceptId)
        $cancel = [Dialogs]::Child($open, 'Button', $cancelId)
        if ($box -ne [IntPtr]::Zero -and $accept -ne [IntPtr]::Zero -and $cancel -ne [IntPtr]::Zero) {
            $dialog = $open
            break
        }
    }
    if ($dialog -eq [IntPtr]::Zero) { Start-Sleep -Milliseconds 50 }
}
if ($dialog -eq [IntPtr]::Zero) { Stop-WithDialogsClosed "no folder dialog showed within $WaitMs ms" }

$title = New-Object System.Text.StringBuilder 256
[void][Dialogs]::GetWindowText($dialog, $title, 256)
if ($Action -eq 'cancel') {
    [void][Dialogs]::PostMessage($cancel, $click, [IntPtr]::Zero, [IntPtr]::Zero)
} else {
    [void][Dialogs]::SendText($box, $setText, [IntPtr]::Zero, $Folder)
    [void][Dialogs]::PostMessage($accept, $click, [IntPtr]::Zero, [IntPtr]::Zero)
}

$deadline = [DateTime]::UtcNow.AddMilliseconds($WaitMs)
while ([Dialogs]::IsWindowVisible($dialog)) {
    if ([DateTime]::UtcNow -ge $deadline) { Stop-WithDialogsClosed "the folder dialog did not accept '$Folder'" }
    Start-Sleep -Milliseconds 50
}
Write-Output $title.ToString()
