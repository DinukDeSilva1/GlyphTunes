; Built by CI: ISCC /DAppVersion=x.y.z /DSourceDir=... GlyphTunes.iss
[Setup]
AppId={{7C2E1B4A-93D5-4F6E-A1C8-5B0D9E3F2A71}
AppName=GlyphTunes
AppVersion={#AppVersion}
AppPublisher=GlyphTunes
AppPublisherURL=https://github.com/DinukDeSilva1/GlyphTunes
DefaultDirName={localappdata}\Programs\GlyphTunes
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputBaseFilename=GlyphTunes-Setup-x64
SetupIconFile=..\..\desktopApp\src\desktopMain\resources\logo.ico
UninstallDisplayIcon={app}\glyph-note.ico
ChangesAssociations=yes
Compression=lzma2/ultra64
SolidCompression=yes
LZMAUseSeparateProcess=yes
LZMADictionarySize=131072
LZMANumFastBytes=273
WizardStyle=modern
CloseApplications=yes
RestartApplications=no

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"

[InstallDelete]
; Remove the previous version's libraries so old JARs never mix with new ones.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "..\..\desktopApp\src\desktopMain\resources\logo.ico"; DestDir: "{app}"; DestName: "glyph-note.ico"; Flags: ignoreversion
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\GlyphTunes"; Filename: "{app}\GlyphTunes.exe"; IconFilename: "{app}\glyph-note.ico"
Name: "{autodesktop}\GlyphTunes"; Filename: "{app}\GlyphTunes.exe"; IconFilename: "{app}\glyph-note.ico"; Tasks: desktopicon

[Run]
; Also runs after a silent in-app update, so the app reopens.
Filename: "{app}\GlyphTunes.exe"; Description: "Open GlyphTunes"; Flags: nowait postinstall
