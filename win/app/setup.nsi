; Installateur Windows de BG Tracker : pour l'utilisateur seul, sans droits d'administrateur.
; makensis -DVERSION=1.42 -DROOT=<dossier a installer> -DOUT=<sortie.exe> setup.nsi
Unicode true
SetCompressor /SOLID lzma
SetCompressorDictSize 64
!include MUI2.nsh
!include x64.nsh
!include FileFunc.nsh
!include LogicLib.nsh
!define KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\BGTracker"
Name "BG Tracker"
OutFile "${OUT}"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\BG Tracker"
BrandingText "BG Tracker ${VERSION}"
VIProductVersion "${VERSION}.0.0"
VIAddVersionKey ProductName "BG Tracker"
VIAddVersionKey FileDescription "Installation de BG Tracker"
VIAddVersionKey FileVersion "${VERSION}"
VIAddVersionKey ProductVersion "${VERSION}"
VIAddVersionKey LegalCopyright "GPL-3.0"
!define MUI_ICON "${ROOT}\app\icone.ico"
!define MUI_UNICON "${ROOT}\app\icone.ico"
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN "$INSTDIR\BGTracker.exe"
!define MUI_FINISHPAGE_NOREBOOTSUPPORT
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "French"
!insertmacro MUI_LANGUAGE "English"
LangString T64 ${LANG_FRENCH} "BG Tracker demande Windows 10 ou 11 en 64 bits."
LangString T64 ${LANG_ENGLISH} "BG Tracker needs 64-bit Windows 10 or 11."
LangString TBUSY ${LANG_FRENCH} "BG Tracker est encore ouvert. Ferme-le puis clique sur OK."
LangString TBUSY ${LANG_ENGLISH} "BG Tracker is still open. Close it, then click OK."
LangString TDATA ${LANG_FRENCH} "Supprimer aussi tes parties enregistrées et tes réglages ?"
LangString TDATA ${LANG_ENGLISH} "Also delete your recorded games and settings?"
LangString TDESK ${LANG_FRENCH} "Raccourci sur le bureau"
LangString TDESK ${LANG_ENGLISH} "Desktop shortcut"
Var UPDATE

; Demande a l'appli de se fermer, puis attend qu'elle ait fini.
!macro CLOSEAPP un
Function ${un}CloseApp
  StrCpy $1 0
  ${Do}
    System::Call 'kernel32::OpenMutexW(i 0x100000, i 0, w "Local\BGTrackerApp") p .r0'
    ${If} $0 P= 0
      ${ExitDo}
    ${EndIf}
    System::Call 'kernel32::CloseHandle(p r0)'
    ${If} $1 = 0
      CreateDirectory "$APPDATA\BG Tracker"
      FileOpen $2 "$APPDATA\BG Tracker\quitter" w
      FileClose $2
    ${EndIf}
    Sleep 250
    IntOp $1 $1 + 1
    ${If} $1 > 80
      MessageBox MB_OKCANCEL|MB_ICONEXCLAMATION "$(TBUSY)" /SD IDCANCEL IDOK +2
      Abort
      StrCpy $1 0
    ${EndIf}
  ${Loop}
  Delete "$APPDATA\BG Tracker\quitter"
FunctionEnd
!macroend
!insertmacro CLOSEAPP ""
!insertmacro CLOSEAPP "un."

Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_OK|MB_ICONSTOP "$(T64)" /SD IDOK
    Abort
  ${EndIf}
  StrCpy $UPDATE 0
  ${GetParameters} $0
  ClearErrors
  ${GetOptions} $0 "/UPDATE" $1
  ${IfNot} ${Errors}
    StrCpy $UPDATE 1
    SetSilent silent
  ${EndIf}
FunctionEnd

Section "BG Tracker"
  SectionIn RO
  Call CloseApp
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  SetOutPath "$INSTDIR"
  File /r "${ROOT}\*.*"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortcut "$SMPROGRAMS\BG Tracker.lnk" "$INSTDIR\BGTracker.exe"
  WriteRegStr HKCU "${KEY}" "DisplayName" "BG Tracker"
  WriteRegStr HKCU "${KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${KEY}" "DisplayIcon" "$INSTDIR\BGTracker.exe"
  WriteRegStr HKCU "${KEY}" "Publisher" "BG Tracker"
  WriteRegStr HKCU "${KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "${KEY}" "URLInfoAbout" "https://github.com/cricricri01/BgTracker"
  WriteRegDWORD HKCU "${KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${KEY}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  WriteRegDWORD HKCU "${KEY}" "EstimatedSize" $0
SectionEnd

Section "$(TDESK)"
  ${If} $UPDATE = 0
    CreateShortcut "$DESKTOP\BG Tracker.lnk" "$INSTDIR\BGTracker.exe"
  ${EndIf}
SectionEnd

Function .onInstSuccess
  ${If} $UPDATE = 1
    Exec '"$INSTDIR\BGTracker.exe"'
  ${EndIf}
FunctionEnd

Section "Uninstall"
  Call un.CloseApp
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  RMDir /r "$INSTDIR\licences"
  Delete "$INSTDIR\BGTracker.exe"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  Delete "$SMPROGRAMS\BG Tracker.lnk"
  Delete "$DESKTOP\BG Tracker.lnk"
  DeleteRegKey HKCU "${KEY}"
  MessageBox MB_YESNO|MB_ICONQUESTION|MB_DEFBUTTON2 "$(TDATA)" /SD IDNO IDNO +2
  RMDir /r "$APPDATA\BG Tracker"
SectionEnd
