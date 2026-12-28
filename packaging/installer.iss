; The Windows installer for Tournament Master 2, made with Inno Setup.
; build-installer.ps1 runs this and supplies AppVersion and AppImage, the folder holding the bundled app.

#define AppName "Tournament Master 2"
#define AppExe AppName + ".exe"
#define AppSite "https://github.com/William-Shaw32/Tournament-Manager"

[Setup]
; Windows recognizes the installed app by this ID, so it must never change. A new one would install a second copy.
AppId={{5D097DD6-3FB1-4FAF-BA66-BFE1AD476103}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} version {#AppVersion}
AppPublisher=William Shaw
AppPublisherURL={#AppSite}
VersionInfoVersion={#AppVersion}

; Installs for the current user only, which needs no administrator password now or for any update
PrivilegesRequired=lowest
DefaultDirName={autopf}\{#AppName}
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0

; Asks only about the desktop shortcut
DisableWelcomePage=yes
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes

; Closes a running copy before replacing it, after asking unless it runs silently. The code at the end closes it
; normally first. Windows cannot do that itself, since the bundled app also has a background process with no window.
CloseApplications=force
RestartApplications=no

OutputBaseFilename=TournamentMasterSetup
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern dark
SetupIconFile=tournament-master.ico
WizardSmallImageFile=installer-paddle.png
UninstallDisplayName={#AppName}
UninstallDisplayIcon={app}\{#AppExe}

[Messages]
WizardSelectTasks=Ready to install
SelectTasksDesc={#AppName} version {#AppVersion} is about to be installed.
SelectTasksLabel2=Choose whether you would like a shortcut, then click Install.

[Tasks]
Name: "desktopicon"; Description: "Put a shortcut on the desktop"

[InstallDelete]
; Clears out the previous version first, so files that a new version no longer has do not stay behind
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[UninstallDelete]
; The record of update checks, which the app keeps apart from its own files so that updating leaves it alone
Type: files; Name: "{localappdata}\{#AppName}\updates.log"
Type: dirifempty; Name: "{localappdata}\{#AppName}"

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
; After an update the app opens again by itself. After installing by hand, the last page offers to open it.
Filename: "{app}\{#AppExe}"; Flags: nowait skipifnotsilent
Filename: "{app}\{#AppExe}"; Description: "Open {#AppName}"; Flags: nowait postinstall skipifsilent

[Code]
{ Leaves only a line of text and the progress bar in a small window. An update has already been agreed to in the app,
  so it needs none of what the installer shows the first time. }
procedure ShowOnlyProgress;
var
  Words: TNewStaticText;
  Width, Height: Integer;
begin
  Width := WizardForm.Width;
  Height := WizardForm.Height;
  WizardForm.Caption := '{#AppName}';
  WizardForm.BorderStyle := bsSingle;
  WizardForm.ClientWidth := ScaleX(380);
  WizardForm.ClientHeight := ScaleY(88);
  WizardForm.Left := WizardForm.Left + (Width - WizardForm.Width) div 2;
  WizardForm.Top := WizardForm.Top + (Height - WizardForm.Height) div 2;

  Words := TNewStaticText.Create(WizardForm);
  Words.Parent := WizardForm;
  Words.Caption := 'Installing update...';
  Words.Left := ScaleX(20);
  Words.Top := ScaleY(18);

  WizardForm.ProgressGauge.Parent := WizardForm;
  WizardForm.ProgressGauge.SetBounds(ScaleX(20), ScaleY(46), WizardForm.ClientWidth - ScaleX(40), ScaleY(18));

  { Setup presses its own buttons to move along, so they wait just out of sight instead of being hidden }
  WizardForm.BackButton.Top := WizardForm.ClientHeight;
  WizardForm.NextButton.Top := WizardForm.ClientHeight;
  WizardForm.CancelButton.Top := WizardForm.ClientHeight;
  WizardForm.Bevel.Visible := False;
  WizardForm.OuterNotebook.Visible := False;
end;

{ Only the app runs the installer silently, to update itself }
procedure InitializeWizard;
begin
  if WizardSilent then
    ShowOnlyProgress;
end;

{ The shortcut page is the last one before installing, so its button says so }
procedure CurPageChanged(CurPageID: Integer);
begin
  if CurPageID = wpSelectTasks then
    WizardForm.NextButton.Caption := SetupMessage(msgButtonInstall);
end;

{ Closes the installed copy as if its window had been closed, which takes a moment instead of the half minute Windows
  would wait before forcing it. Copies running from any other folder are left alone. }
procedure CloseInstalledCopy;
var
  Locator, Service, Programs, Item: Variant;
  I, ExitCode: Integer;
  Closed: Boolean;
begin
  Closed := False;
  Locator := CreateOleObject('WbemScripting.SWbemLocator');
  Service := Locator.ConnectServer('.', 'root\CIMV2');
  Programs := Service.ExecQuery('SELECT ProcessId, ExecutablePath FROM Win32_Process WHERE Name = "{#AppExe}"');
  for I := 0 to Programs.Count - 1 do
  begin
    Item := Programs.ItemIndex(I);
    if not VarIsNull(Item.ExecutablePath) then
      if CompareText(Item.ExecutablePath, ExpandConstant('{app}\{#AppExe}')) = 0 then
      begin
        Exec(ExpandConstant('{sys}\taskkill.exe'), '/PID ' + IntToStr(Item.ProcessId), '', SW_HIDE,
          ewWaitUntilTerminated, ExitCode);
        Closed := True;
      end;
  end;
  if Closed then
    Sleep(2000);
end;

{ Closes the app just before its files are replaced, unless the person chose not to }
procedure CurStepChanged(CurStep: TSetupStep);
begin
  if (CurStep = ssInstall) and not WizardForm.PreparingNoRadio.Checked then
  begin
    try
      CloseInstalledCopy;
    except
      { Windows closes it instead, only more slowly }
      Log('Could not close the app normally: ' + GetExceptionMessage);
    end;
  end;
end;
