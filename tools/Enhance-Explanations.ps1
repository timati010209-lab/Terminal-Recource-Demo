param(
    [Parameter(Mandatory=$true)][string]$TestsJson
)

$ErrorActionPreference = 'Stop'

$Defs = @(
    @{ Pattern = 'запись|record'; Text = 'запись в таблице - это одна строка данных, состоящая из связанных полей' }
    @{ Pattern = 'таблица|table'; Text = 'таблица хранит множество записей и задает структуру полей' }
    @{ Pattern = 'сущность|entity'; Text = 'сущность описывает объект предметной области, а не конкретную строку данных' }
    @{ Pattern = 'индекс|index'; Text = 'индекс ускоряет поиск и сортировку, но не является набором пользовательских данных' }
    @{ Pattern = 'представлен|views?|view'; Text = 'представление показывает результат запроса к одной или нескольким таблицам' }
    @{ Pattern = 'create'; Text = 'CREATE создает объекты базы данных: таблицы, базы, индексы и другие структуры' }
    @{ Pattern = 'select'; Text = 'SELECT выбирает данные из таблиц' }
    @{ Pattern = 'insert|добав'; Text = 'INSERT добавляет новые записи' }
    @{ Pattern = 'update|обнов'; Text = 'UPDATE изменяет существующие записи' }
    @{ Pattern = 'delete|удал'; Text = 'DELETE удаляет записи' }
    @{ Pattern = 'where'; Text = 'WHERE задает условие отбора строк' }
    @{ Pattern = 'order by'; Text = 'ORDER BY задает порядок сортировки результата' }
    @{ Pattern = 'default'; Text = 'DEFAULT задает значение по умолчанию для поля' }
    @{ Pattern = 'margin-left'; Text = 'margin-left задает внешний левый отступ' }
    @{ Pattern = 'border-right'; Text = 'border-right описывает правую границу элемента' }
    @{ Pattern = 'padding-left'; Text = 'padding-left задает внутренний левый отступ' }
    @{ Pattern = 'padding-top'; Text = 'padding-top задает внутренний верхний отступ' }
    @{ Pattern = 'width'; Text = 'width задает ширину элемента' }
    @{ Pattern = 'border-bottom-width'; Text = 'border-bottom-width задает толщину нижней границы' }
    @{ Pattern = 'border-bottom-color'; Text = 'border-bottom-color задает цвет нижней границы' }
    @{ Pattern = 'border-color'; Text = 'border-color задает цвет сразу для всех границ' }
    @{ Pattern = 'background-attachment'; Text = 'background-attachment управляет прокруткой фонового изображения' }
    @{ Pattern = 'background-repeat'; Text = 'background-repeat управляет повторением фонового изображения' }
    @{ Pattern = 'text-decoration-line'; Text = 'text-decoration-line указывает тип декоративной линии у текста' }
    @{ Pattern = 'text-decoration'; Text = 'text-decoration задает декоративные линии текста: подчеркивание, зачеркивание и другие' }
    @{ Pattern = 'text-indent'; Text = 'text-indent задает отступ первой строки' }
    @{ Pattern = 'text-align'; Text = 'text-align задает горизонтальное выравнивание текста' }
    @{ Pattern = 'underline'; Text = 'underline означает подчеркивание текста' }
    @{ Pattern = 'letter-spacing'; Text = 'letter-spacing задает расстояние между буквами' }
    @{ Pattern = 'text-transform'; Text = 'text-transform меняет регистр символов' }
    @{ Pattern = 'animation-duration'; Text = 'animation-duration задает длительность анимации' }
    @{ Pattern = 'animation-fill-mode'; Text = 'animation-fill-mode определяет состояние элемента до или после анимации' }
    @{ Pattern = '^animation$'; Text = 'animation - сокращенное свойство для набора параметров анимации' }
    @{ Pattern = 'transform-origin'; Text = 'transform-origin задает точку, относительно которой выполняется трансформация' }
    @{ Pattern = 'pointer-events'; Text = 'pointer-events управляет реакцией элемента на события указателя' }
    @{ Pattern = 'list-style-type'; Text = 'list-style-type задает тип маркеров или нумерации списка' }
    @{ Pattern = 'parsefloat'; Text = 'parseFloat преобразует строку в число с плавающей точкой' }
    @{ Pattern = 'parseint'; Text = 'parseInt преобразует строку в целое число' }
    @{ Pattern = 'number\('; Text = 'Number пытается преобразовать значение в числовой тип' }
    @{ Pattern = 'boolean\('; Text = 'Boolean преобразует значение к логическому типу' }
    @{ Pattern = 'условие'; Text = 'условие - логическое выражение, по которому выбирается дальнейшее действие' }
    @{ Pattern = 'new classname'; Text = 'new ClassName() создает экземпляр класса в PHP' }
    @{ Pattern = 'translate'; Text = 'атрибут translate разрешает или запрещает автоматический перевод содержимого' }
    @{ Pattern = '\bnav\b'; Text = 'тег NAV выделяет область навигации' }
    @{ Pattern = 'configuration\.php'; Text = 'configuration.php хранит основные настройки Joomla, включая параметры базы данных' }
    @{ Pattern = 'article manager'; Text = 'Article Manager используется для создания и управления материалами Joomla' }
    @{ Pattern = 'module manager'; Text = 'Module Manager управляет модулями, но не является основным редактором материалов' }
    @{ Pattern = 'plugin manager'; Text = 'Plugin Manager управляет плагинами, которые реагируют на события системы' }
    @{ Pattern = 'user manager'; Text = 'User Manager используется для управления пользователями' }
    @{ Pattern = 'media manager'; Text = 'Media Manager предназначен для файлов и изображений' }
    @{ Pattern = 'components?'; Text = 'Components в Joomla добавляют крупные функции и собственные разделы админ-панели' }
    @{ Pattern = 'templates?'; Text = 'Templates отвечают за внешний вид сайта' }
    @{ Pattern = 'modules?'; Text = 'Modules обычно выводят блоки интерфейса или расширяют Drupal' }
    @{ Pattern = 'plugins?'; Text = 'Plugins расширяют поведение системы через события' }
    @{ Pattern = 'package file'; Text = 'Package file - установка расширения из загруженного пакета' }
    @{ Pattern = 'template\.css'; Text = 'template.css обычно содержит стили шаблона Joomla' }
    @{ Pattern = 'version control system'; Text = 'Version Control System - система контроля версий' }
    @{ Pattern = 'joomla 1\.5'; Text = 'в Joomla 1.5 появилась поддержка MVC в расширениях' }
    @{ Pattern = 'php и html'; Text = 'шаблоны Joomla пишутся на PHP с HTML-разметкой' }
    @{ Pattern = 'в базе данных'; Text = 'статьи и структурированный контент CMS хранятся в базе данных' }
    @{ Pattern = '^update$'; Text = 'Update означает штатное обновление установленной системы' }
    @{ Pattern = 'файлы на сервере'; Text = 'изображения хранятся как файлы в каталогах сайта' }
    @{ Pattern = 'weather forecast'; Text = 'Weather Forecast не относится к стандартным модулям Joomla' }
    @{ Pattern = '7\.2\.5'; Text = 'для Joomla 4 в учебной базе указана минимальная версия PHP 7.2.5' }
    @{ Pattern = 'rsform'; Text = 'RSForm! Pro - расширение Joomla для создания форм' }
    @{ Pattern = 'akeeba backup'; Text = 'Akeeba Backup - популярное расширение для резервного копирования Joomla' }
    @{ Pattern = 'ordering'; Text = 'Ordering задает порядок отображения элементов или модулей' }
    @{ Pattern = 'mass mail'; Text = 'Mass Mail отвечает за массовую отправку email пользователям Joomla' }
    @{ Pattern = '^seo$'; Text = 'SEO связано с оптимизацией сайта для поисковых систем' }
    @{ Pattern = 'menu manager'; Text = 'Menu Manager используется для создания и управления меню' }
    @{ Pattern = 'access control list|acl'; Text = 'ACL - список контроля доступа, то есть правила прав пользователей' }
    @{ Pattern = 'http/1\.1'; Text = 'HTTP/1.1 используется браузером при работе с веб-интерфейсом установки' }
    @{ Pattern = 'installation\.php'; Text = 'installation.php относится к процессу установки Joomla' }
    @{ Pattern = 'drupal'; Text = 'Drupal - CMS для создания и управления сайтами' }
    @{ Pattern = '^core$'; Text = 'Core - ядро Drupal' }
    @{ Pattern = '^theme$'; Text = 'Theme отвечает за дизайн Drupal' }
    @{ Pattern = '^role$'; Text = 'Role описывает роль пользователя и набор прав' }
    @{ Pattern = 'permissions'; Text = 'permissions задают разрешения и доступы пользователей' }
    @{ Pattern = 'wordpress\.com'; Text = 'WordPress.com - размещенный сервис, а WordPress.org - дистрибутив CMS для самостоятельной установки' }
    @{ Pattern = 'wp-login\.php'; Text = 'wp-login.php - стандартный адрес входа в админ-панель WordPress' }
    @{ Pattern = 'content management system|cms'; Text = 'CMS - система управления содержимым сайта' }
)

function Clean([string]$Value) {
    return (($Value -replace '\s+', ' ').Trim())
}

function Letter([int]$Index) {
    return [string][char]([int][char]'A' + $Index)
}

function Sentence([string]$Value) {
    $text = Clean $Value
    if ($text.Length -eq 0) { return $text }
    return $text.Substring(0, 1).ToUpperInvariant() + $text.Substring(1)
}

function Describe([string]$Value) {
    $text = Clean $Value
    foreach ($def in $Defs) {
        if ($text -match $def.Pattern) {
            return $def.Text
        }
    }
    if ($text -match '^\d+(\.\d+)?$') {
        return "это числовое значение $text, но вопрос требует другое конкретное значение"
    }
    if ($text -match '\.php$') {
        return 'это PHP-файл, но у него другое назначение в структуре сайта'
    }
    if ($text -match '\.css$') {
        return 'это CSS-файл, но в данном вопросе требуется другой файл стилей'
    }
    if ($text -match 'manager') {
        return 'это менеджер другого раздела админ-панели'
    }
    return ''
}

function Intent([string]$Question, [string]$CorrectAnswer) {
    $q = (Clean $Question).ToLowerInvariant()
    $answer = Clean $CorrectAnswer
    if ($q.Contains('что делает')) { return "спрашивается действие команды, и ему соответствует `"$answer`"" }
    if ($q.Contains('для чего') -or $q.Contains('используется')) { return "спрашивается назначение, и ему соответствует `"$answer`"" }
    if ($q.Contains('какой файл')) { return "спрашивается конкретный файл, и им является `"$answer`"" }
    if ($q.Contains('какой компонент')) { return "спрашивается конкретный компонент, и им является `"$answer`"" }
    if ($q.Contains('какое свойство') -or $q.Contains('свойство')) { return "спрашивается конкретное свойство, и им является `"$answer`"" }
    if ($q.Contains('какая') -or $q.Contains('какой') -or $q.Contains('какое')) { return "спрашивается конкретный термин или значение, и подходит `"$answer`"" }
    if ($q.Contains('определение')) { return "спрашивается определение термина, и его дает вариант `"$answer`"" }
    return "по смыслу вопроса требуется `"$answer`""
}

function CorrectExplanation($Question, $CorrectAnswer, [int]$CorrectIndex) {
    $answer = Clean $CorrectAnswer
    $desc = Describe $CorrectAnswer
    if ([string]::IsNullOrWhiteSpace($desc)) {
        $desc = "Эта формулировка напрямую раскрывает то, что спрашивается в вопросе"
    }
    return "Правильный ответ: $(Letter $CorrectIndex) - $answer. $(Sentence $desc). Поэтому этот вариант отвечает на формулировку вопроса."
}

function WrongExplanation($Question, $WrongAnswer, $CorrectAnswer, [int]$WrongIndex, [int]$CorrectIndex) {
    $wrong = Clean $WrongAnswer
    $right = Clean $CorrectAnswer
    $wrongDesc = Describe $wrong
    if ([string]::IsNullOrWhiteSpace($wrongDesc)) {
        $wrongDesc = 'эта формулировка описывает другой термин, признак или действие и не совпадает с требованием вопроса'
    }
    return "$(Letter $WrongIndex) - неверно: $(Sentence $wrongDesc). В этом вопросе $(Intent $Question $right), поэтому правильный вариант - $(Letter $CorrectIndex) ($right)."
}

$data = Get-Content -LiteralPath $TestsJson -Raw | ConvertFrom-Json
$total = 0

foreach ($test in $data.tests) {
    foreach ($q in $test.questions) {
        $correctAnswer = $q.options[$q.correctIndex]
        $q.explanation = CorrectExplanation $q.text $correctAnswer $q.correctIndex
        $wrongExplanations = New-Object System.Collections.Generic.List[string]
        for ($i = 0; $i -lt $q.options.Count; $i++) {
            if ($i -eq $q.correctIndex) {
                $wrongExplanations.Add($q.explanation)
            } else {
                $wrongExplanations.Add((WrongExplanation $q.text $q.options[$i] $correctAnswer $i $q.correctIndex))
            }
        }

        if ($q.PSObject.Properties.Name -contains 'wrongExplanations') {
            $q.wrongExplanations = $wrongExplanations.ToArray()
        } else {
            $q | Add-Member -NotePropertyName wrongExplanations -NotePropertyValue $wrongExplanations.ToArray()
        }
        $total++
    }
}

$data.version = 2
if ($data.PSObject.Properties.Name -contains 'explanations') {
    $data.explanations = 'generated'
} else {
    $data | Add-Member -NotePropertyName explanations -NotePropertyValue 'generated'
}
$data.generatedAt = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')

$json = $data | ConvertTo-Json -Depth 20
[IO.File]::WriteAllText($TestsJson, $json, [Text.UTF8Encoding]::new($false))
Write-Output "Enhanced explanations for $total questions"
