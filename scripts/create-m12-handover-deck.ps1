param(
    [string]$OutputDirectory = 'target/acceptance'
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$images = Join-Path $root 'target/visual-qa/m12-browser'
$output = [IO.Path]::GetFullPath((Join-Path $root $OutputDirectory))
New-Item -ItemType Directory -Force -Path $output | Out-Null

function Rgb([int]$r, [int]$g, [int]$b) { return $r + 256 * $g + 65536 * $b }

$navy = Rgb 28 36 44
$ink = Rgb 24 36 48
$coral = Rgb 232 111 81
$paper = Rgb 246 250 253
$muted = Rgb 79 98 114

function Add-Text($slide, [string]$value, [double]$x, [double]$y, [double]$w, [double]$h,
                  [int]$size, [int]$color, [bool]$bold = $false) {
    $shape = $slide.Shapes.AddTextbox(1, $x, $y, $w, $h)
    $shape.TextFrame.MarginLeft = 0
    $shape.TextFrame.MarginRight = 0
    $shape.TextFrame.MarginTop = 0
    $shape.TextFrame.MarginBottom = 0
    $shape.TextFrame.WordWrap = -1
    $shape.TextFrame.TextRange.Text = $value
    $shape.TextFrame.TextRange.Font.Name = 'Arial'
    $shape.TextFrame.TextRange.Font.Size = $size
    $shape.TextFrame.TextRange.Font.Color.RGB = $color
    $shape.TextFrame.TextRange.Font.Bold = [int]$bold * -1
    return $shape
}

function Add-Picture($slide, [string]$filename, [double]$x, [double]$y, [double]$w, [double]$h) {
    $full = Join-Path $images $filename
    if (-not (Test-Path -LiteralPath $full)) { throw "Missing browser capture: $full" }
    return $slide.Shapes.AddPicture($full, 0, -1, $x, $y, $w, $h)
}

function New-Slide($deck, [string]$title, [string]$body, [string]$imageFile = '', [double]$bodyWidth = 875) {
    $body = $body.Replace('\n', [Environment]::NewLine)
    $slide = $deck.Slides.Add($deck.Slides.Count + 1, 12)
    $slide.Background.Fill.Solid()
    $slide.Background.Fill.ForeColor.RGB = $paper
    Add-Text $slide 'AMBERGRIS  /  M12' 36 25 250 18 10 $coral $true | Out-Null
    Add-Text $slide $title 36 56 880 62 31 $ink $true | Out-Null
    if ($imageFile) {
        Add-Text $slide $body 36 145 245 330 19 $muted | Out-Null
        Add-Picture $slide $imageFile 345 125 570 401 | Out-Null
    } else {
        Add-Text $slide $body 36 150 $bodyWidth 300 21 $muted | Out-Null
    }
    Add-Text $slide '06/12/2026' 36 510 92 18 10 $muted | Out-Null
    return $slide
}

$powerpoint = $null
$deck = $null
try {
    $powerpoint = New-Object -ComObject PowerPoint.Application
    $deck = $powerpoint.Presentations.Add()
    $deck.PageSetup.SlideWidth = 960
    $deck.PageSetup.SlideHeight = 540

    $cover = $deck.Slides.Add(1, 12)
    $cover.Background.Fill.Solid()
    $cover.Background.Fill.ForeColor.RGB = $navy
    Add-Text $cover 'Ambergris' 50 115 840 85 55 (Rgb 255 255 255) $true | Out-Null
    Add-Text $cover 'Nghiệm thu hệ thống quản lý nhà hàng' 50 220 820 52 27 (Rgb 255 255 255) | Out-Null
    Add-Text $cover 'M00 + M12  ·  06/12/2026' 50 390 790 35 19 $coral $true | Out-Null

    New-Slide $deck 'Luồng nghiệp vụ đã chạy trên Oracle' "Đăng nhập → đặt bàn → nhận khách → gọi món → hóa đơn → thanh toán.\n\nChrome đi qua Spring Security và Spring MVC trên một máy chủ khởi động mới." 'dashboard-1280.png' | Out-Null
    New-Slide $deck 'Đặt bàn và nhận khách' "Đặt bàn được xác nhận trước khi mở phiên.\n\nBàn chuyển sang đang phục vụ khi khách đến; server kiểm tra xung đột." 'reservation-form-1280.png' | Out-Null
    New-Slide $deck 'POS: món theo kg và theo suất' "1,800 kg × 2.850.000 đ\n2 suất × 480.000 đ\n\nTổng tạm tính: 6.090.000 đ. Giá được kiểm tra lại từ Oracle khi gửi bếp." 'pos-cart-1280.png' | Out-Null
    New-Slide $deck 'Thu tiền và giải phóng bàn' "Hóa đơn 6.090.000 đ được thanh toán đủ.\n\nOracle xác nhận hóa đơn PAID, phiên CLOSED và bàn không còn phiên ACTIVE." 'bill-paid-1280.png' | Out-Null

    New-Slide $deck 'Giao diện trên điện thoại' "POS và hóa đơn tại viewport 390 px. Bài kiểm tra cũng chụp bản 768 và 1280 px để rà bố cục." '' 350 | Out-Null
    $mobile = $deck.Slides.Item($deck.Slides.Count)
    Add-Picture $mobile 'pos-cart-390.png' 430 125 181 392 | Out-Null
    Add-Picture $mobile 'bill-paid-390.png' 665 125 181 392 | Out-Null

    New-Slide $deck 'Đối chiếu SQL và bản sao lưu' "Doanh thu giao dịch thử: 6.090.000 đ. SQL trực tiếp, Dashboard và Báo cáo cùng giá trị.\n\nData Pump export schema NHHS_USER đã hoàn tất; impdp SQLFILE đọc được dump. Chưa thử restore vào PDB riêng." | Out-Null
    New-Slide $deck 'Việc cần xác nhận trước khi bảo vệ' "Đặt lại mật khẩu manager01 bằng script tương tác.\n\nThử đăng nhập với các tài khoản demo, in hóa đơn trên thiết bị thật và diễn tập kịch bản 8–10 phút.\n\nStitch có HTML của 22 màn hình; API không trả screenshot riêng để so pixel." | Out-Null

    $pptxPath = Join-Path $output 'Ambergris_M12_Nghiem_thu.pptx'
    if (Test-Path -LiteralPath $pptxPath) { Remove-Item -LiteralPath $pptxPath }
    $deck.SaveAs($pptxPath, 24)
    $renderDir = Join-Path $output 'slides-preview'
    New-Item -ItemType Directory -Force -Path $renderDir | Out-Null
    $deck.Export($renderDir, 'PNG', 1280, 720)
    Write-Output "PPTX: $pptxPath"
    Write-Output "Previews: $renderDir"

} finally {
    if ($deck) { $deck.Close(); [void][Runtime.InteropServices.Marshal]::ReleaseComObject($deck) }
    if ($powerpoint) { $powerpoint.Quit(); [void][Runtime.InteropServices.Marshal]::ReleaseComObject($powerpoint) }
}
