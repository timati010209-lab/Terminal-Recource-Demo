param(
    [Parameter(Mandatory=$true)][string]$HistoryFolder,
    [Parameter(Mandatory=$true)][string]$OutFile
)

$ErrorActionPreference = 'Stop'

function Get-Paragraphs {
    param([string]$Path)

    $tmp = Join-Path $env:TEMP ('terminalresource_docx_' + [guid]::NewGuid())
    New-Item -ItemType Directory -Path $tmp | Out-Null
    try {
        $zipPath = Join-Path $tmp 'source.zip'
        Copy-Item -LiteralPath $Path -Destination $zipPath -Force
        Expand-Archive -LiteralPath $zipPath -DestinationPath $tmp
        [xml]$xml = Get-Content -LiteralPath (Join-Path $tmp 'word\document.xml') -Encoding UTF8 -Raw
        $ns = New-Object System.Xml.XmlNamespaceManager($xml.NameTable)
        $ns.AddNamespace('w', 'http://schemas.openxmlformats.org/wordprocessingml/2006/main')

        foreach ($p in $xml.SelectNodes('//w:p', $ns)) {
            $text = ($p.SelectNodes('.//w:t', $ns) | ForEach-Object { $_.'#text' }) -join ''
            $text = ($text -replace [char]0x00A0, ' ').Trim()
            if ($text.Length -gt 0) {
                $text
            }
        }
    }
    finally {
        if (Test-Path -LiteralPath $tmp) {
            Remove-Item -LiteralPath $tmp -Recurse -Force
        }
    }
}

function Get-SectionFromName {
    param([string]$FileName)

    if ($FileName -match '70') { return 'Легкие вопросы' }
    if ($FileName -match '50') { return 'Средние вопросы' }
    if ($FileName -match '30') { return 'Сложные вопросы' }
    if ($FileName -match '150') { return 'Смешанная база' }
    return 'История Казахстана'
}

function Convert-AnswerLetterToIndex {
    param([string]$Letter)

    $normalized = $Letter.Trim().ToUpperInvariant()
    switch ($normalized) {
        'А' { return 0 }
        'A' { return 0 }
        'В' { return 1 }
        'B' { return 1 }
        'С' { return 2 }
        'C' { return 2 }
        'Д' { return 3 }
        'D' { return 3 }
        'Е' { return 4 }
        'E' { return 4 }
        default { return -1 }
    }
}

function New-QuestionObject {
    param(
        [string]$Section,
        [string]$Text,
        [System.Collections.Generic.List[string]]$Options,
        [int]$CorrectIndex,
        [string]$Explanation,
        [string]$Source
    )

    $correctLetter = [string][char]([int][char]'A' + $CorrectIndex)
    $correctText = $Options[$CorrectIndex]
    $reason = $Explanation.Trim()
    if ($reason -match '^Аргументация:\s*(.+)$') {
        $reason = $Matches[1].Trim()
    }
    if ($reason.Length -eq 0) {
        $reason = "Правильный ответ: $correctLetter) $correctText."
    }

    $wrong = @()
    for ($i = 0; $i -lt $Options.Count; $i++) {
        $letter = [string][char]([int][char]'A' + $i)
        if ($i -eq $CorrectIndex) {
            $wrong += "Правильный ответ: $letter) $($Options[$i]). $reason"
        }
        else {
            $wrong += "$letter) $($Options[$i]) - неверно. $reason"
        }
    }

    [pscustomobject]@{
        section = $Section
        text = $Text.Trim()
        options = $Options.ToArray()
        correctIndex = $CorrectIndex
        explanation = "Правильный ответ: $correctLetter) $correctText. $reason"
        wrongExplanations = $wrong
        source = $Source
    }
}

function Convert-DocxToQuestions {
    param([string]$Path)

    $source = [IO.Path]::GetFileName($Path)
    $section = Get-SectionFromName -FileName $source
    $questions = New-Object System.Collections.Generic.List[object]
    $currentText = ''
    $options = New-Object System.Collections.Generic.List[string]
    $answerIndex = -1
    $explanation = ''

    function Finish-Question {
        if ($script:answerIndex -lt 0 -and $script:explanation -match 'вариант\s+[—-]\s*([A-EАВСДЕ])\)') {
            $script:answerIndex = Convert-AnswerLetterToIndex $Matches[1]
        }
        if ($script:currentText.Trim().Length -eq 0 -or $script:options.Count -lt 2 -or $script:answerIndex -lt 0 -or $script:answerIndex -ge $script:options.Count) {
            return
        }
        $script:questions.Add((New-QuestionObject `
                    -Section $script:section `
                    -Text $script:currentText `
                    -Options $script:options `
                    -CorrectIndex $script:answerIndex `
                    -Explanation $script:explanation `
                    -Source $script:source))
    }

    $script:source = $source
    $script:section = $section
    $script:questions = $questions
    $script:currentText = $currentText
    $script:options = $options
    $script:answerIndex = $answerIndex
    $script:explanation = $explanation

    foreach ($raw in Get-Paragraphs -Path $Path) {
        $text = $raw.Trim()

        if ($text -match '^(ТЕСТ ПО|150 вопросов)') {
            continue
        }
        if ($text -match '^[★*]?\s*(Л[ЕЁ]ГКИЕ|СРЕДНИЕ|СЛОЖНЫЕ)\s+ВОПРОСЫ') {
            $clean = ($text -replace '^[★*]\s*', '').Trim()
            $script:section = ($clean -replace '\s*\(\d+\)\s*$', '').ToLowerInvariant()
            $script:section = (Get-Culture).TextInfo.ToTitleCase($script:section)
            continue
        }

        if ($text -match '^([A-EАВСДЕ])\)\s*(?:→\s*)?(.+)$') {
            $script:options.Add($Matches[2].Trim())
            continue
        }

        if ($text -match '^(?:Ответ:\s*)?([A-EАВСДЕ])\.?$') {
            $script:answerIndex = Convert-AnswerLetterToIndex $Matches[1]
            continue
        }

        if ($text -match '^Аргументация:\s*(.+)$') {
            $script:explanation = $text
            Finish-Question
            $script:currentText = ''
            $script:options = New-Object System.Collections.Generic.List[string]
            $script:answerIndex = -1
            $script:explanation = ''
            continue
        }

        if ($script:currentText.Trim().Length -gt 0 -and $script:options.Count -gt 0) {
            Finish-Question
            $script:options = New-Object System.Collections.Generic.List[string]
            $script:answerIndex = -1
            $script:explanation = ''
        }

        if ($text -match '^\d+\.\s*(.+)$') {
            $script:currentText = $Matches[1].Trim()
        }
        elseif ($script:currentText.Trim().Length -eq 0) {
            $script:currentText = $text
        }
        elseif ($script:options.Count -eq 0) {
            $script:currentText = ($script:currentText + ' ' + $text).Trim()
        }
    }

    Finish-Question
    $questions.ToArray()
}

$files = Get-ChildItem -LiteralPath $HistoryFolder -Filter '*.docx' | Sort-Object Name
if ($files.Count -eq 0) {
    throw "В папке нет DOCX-файлов: $HistoryFolder"
}

$allQuestions = New-Object System.Collections.Generic.List[object]
foreach ($file in $files) {
    $parsed = @(Convert-DocxToQuestions -Path $file.FullName)
    foreach ($question in $parsed) {
        $allQuestions.Add($question)
    }
    Write-Output ("{0}: {1} questions" -f $file.Name, $parsed.Count)
}

$test = [pscustomobject]@{
    id = 'history-kz'
    title = 'История Казахстана'
    source = @($files | ForEach-Object { $_.Name })
    questions = $allQuestions.ToArray()
}

$payload = [pscustomobject]@{
    version = 3
    generatedAt = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
    tests = @($test)
}

$json = $payload | ConvertTo-Json -Depth 16
[IO.File]::WriteAllText($OutFile, $json, [Text.UTF8Encoding]::new($false))

Write-Output ("Итого: {0} questions" -f $allQuestions.Count)



