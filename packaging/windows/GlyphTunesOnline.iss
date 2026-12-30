; The small setup people download. It fetches the full installer from the same release and runs it.
; Built by CI: ISCC /DAppVersion=x.y.z /DFullSha=<sha256> GlyphTunesOnline.iss
#define FullName "GlyphTunes-Full-x64.exe"

[Setup]
AppName=GlyphTunes
AppVersion={#AppVersion}
AppPublisher=GlyphTunes
CreateAppDir=no
Uninstallable=no
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
DisableProgramGroupPage=yes
OutputBaseFilename=GlyphTunes-Setup-x64
SetupIconFile=..\..\desktopApp\src\desktopMain\resources\logo.ico
Compression=lzma2/ultra64
WizardStyle=modern

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"

[Code]
var
  DownloadPage: TDownloadWizardPage;

procedure InitializeWizard;
begin
  DownloadPage := CreateDownloadPage('Downloading GlyphTunes', 'This needs an internet connection.', nil);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  Params: String;
  ResultCode: Integer;
begin
  Result := '';
  DownloadPage.Clear;
  DownloadPage.Add('https://github.com/DinukDeSilva1/GlyphTunes/releases/download/v{#AppVersion}/{#FullName}', '{#FullName}', '{#FullSha}');
  DownloadPage.Show;
  try
    try
      DownloadPage.Download;
    except
      Result := 'Download failed: ' + GetExceptionMessage;
    end;
  finally
    DownloadPage.Hide;
  end;
  if Result <> '' then
    exit;
  { A silent run is an in-app update, which keeps the shortcuts chosen before. }
  if WizardSilent then
    Params := '/SILENT /NORESTART /CLOSEAPPLICATIONS /FORCECLOSEAPPLICATIONS'
  else if WizardIsTaskSelected('desktopicon') then
    Params := '/SILENT /NORESTART /TASKS="desktopicon"'
  else
    Params := '/SILENT /NORESTART /TASKS=""';
  if not Exec(ExpandConstant('{tmp}\{#FullName}'), Params, '', SW_SHOWNORMAL, ewWaitUntilTerminated, ResultCode) then
    Result := 'GlyphTunes could not be installed: ' + SysErrorMessage(ResultCode)
  else if ResultCode <> 0 then
    Result := 'GlyphTunes could not be installed (code ' + IntToStr(ResultCode) + ').';
end;
