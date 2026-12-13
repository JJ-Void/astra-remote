; Astra Remote — Windows installer (Inno Setup 6)
; Installs per-user (no admin rights), into %LOCALAPPDATA%\Programs\Astra Remote.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif

[Setup]
AppId={{6F1E3A52-6B7C-4E59-9C1B-ASTRAREMOTE01}
AppName=Astra Remote
AppVersion={#AppVersion}
AppVerName=Astra Remote {#AppVersion}
AppPublisher=Astra Smart Systems
AppPublisherURL=https://github.com/JJ-Void/astra-remote
AppSupportURL=https://github.com/JJ-Void/astra-remote/issues
VersionInfoVersion={#AppVersion}
VersionInfoDescription=Astra Remote Setup
VersionInfoProductName=Astra Remote
VersionInfoCompany=Astra Smart Systems
DefaultDirName={localappdata}\Programs\Astra Remote
DefaultGroupName=Astra Remote
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
OutputDir=..\dist
OutputBaseFilename=AstraRemote-Setup
SetupIconFile=..\pc\assets\icon.ico
UninstallDisplayIcon={app}\AstraRemote.exe
UninstallDisplayName=Astra Remote
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
CloseApplications=force
RestartApplications=no
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible

[Languages]
Name: "ru"; MessagesFile: "compiler:Languages\Russian.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "autostart"; Description: "Запускать вместе с Windows"; GroupDescription: "Дополнительно:"
Name: "desktopicon"; Description: "Ярлык на рабочем столе"; GroupDescription: "Дополнительно:"; Flags: unchecked

[Files]
Source: "..\dist\AstraRemote\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\Astra Remote"; Filename: "{app}\AstraRemote.exe"
Name: "{group}\Удалить Astra Remote"; Filename: "{uninstallexe}"
Name: "{userdesktop}\Astra Remote"; Filename: "{app}\AstraRemote.exe"; Tasks: desktopicon

[Registry]
; Autostart value (the app manages it too; removed on uninstall either way)
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "AstraRemote"; ValueData: """{app}\AstraRemote.exe"" --minimized"; Tasks: autostart; Flags: uninsdeletevalue
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: none; ValueName: "AstraRemote"; Flags: uninsdeletevalue

[Run]
; The driver is per-machine: msiexec asks for admin rights by itself.
Filename: "msiexec.exe"; Parameters: "/i ""{app}\_internal\vgamepad\win\vigem\install\x64\ViGEmBusSetup_x64.msi"""; Description: "Установить драйвер геймпада ViGEmBus (нужны права администратора)"; Flags: shellexec waituntilterminated postinstall skipifsilent; Check: DriverMissing
Filename: "{app}\AstraRemote.exe"; Description: "Запустить Astra Remote"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{cmd}"; Parameters: "/C taskkill /IM AstraRemote.exe /F"; Flags: runhidden; RunOnceId: "KillApp"

[Code]
function DriverMissing: Boolean;
begin
  Result := not RegKeyExists(HKLM, 'SYSTEM\CurrentControlSet\Services\ViGEmBus');
end;
