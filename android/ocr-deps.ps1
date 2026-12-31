# Download only build dependencies. No screenshots or API keys are used.
param([string]$CacheDir)
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Force $CacheDir | Out-Null
function Get-RadarArtifact($name,$source,$digest) {
    $out=Join-Path $CacheDir $name
    if(!(Test-Path -LiteralPath $out)){
        Invoke-WebRequest -Uri $source -OutFile $out -UseBasicParsing
    }
    if((Get-FileHash -LiteralPath $out).Hash -ne $digest){throw "Invalid checksum: $name"}
}
Get-RadarArtifact 'ort.aar' 'https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.23.2/onnxruntime-android-1.23.2.aar' '82048D1F462218ADAE4BA76477089AB0BA76093D84F733540066DB1A8BA6B827'
Get-RadarArtifact 'rapid.zip' 'https://files.pythonhosted.org/packages/ba/12/1e5497183bdbe782dbb91bad1d0d2297dba4d2831b2652657f7517bfc6df/rapidocr_onnxruntime-1.4.4-py3-none-any.whl' '971d7d5f223a7a808662229df1ef69893809d8457d834e6373d3854bc1782cbf'
Get-RadarArtifact 'ort-LICENSE' 'https://raw.githubusercontent.com/microsoft/onnxruntime/v1.23.2/LICENSE' '2F07C72751AED99790B8A4869CF2311DF85A860B22DED05FA22803587A48922C'
Get-RadarArtifact 'ort-ThirdPartyNotices.txt' 'https://raw.githubusercontent.com/microsoft/onnxruntime/v1.23.2/ThirdPartyNotices.txt' 'E9E90971A8E75A9A8AC0C6412E29C1202D079998389915AA485F46C816C3B4CC'
Get-RadarArtifact 'Apache-2.txt' 'https://www.apache.org/licenses/LICENSE-2.0.txt' 'CFC7749B96F63BD31C3C42B5C471BF756814053E847C10F3EB003417BC523D30'
tar.exe -xf "$CacheDir\ort.aar" classes.jar jni
if($LASTEXITCODE){throw 'ORT unpack failed'}
tar.exe -xf "$CacheDir\rapid.zip" rapidocr_onnxruntime/models
if($LASTEXITCODE){throw 'Model unpack failed'}
Copy-Item jni lib -Recurse
Copy-Item rapidocr_onnxruntime\models\ch_PP-OCRv4_det_infer.onnx assets\det.onnx
Copy-Item rapidocr_onnxruntime\models\ch_PP-OCRv4_rec_infer.onnx assets\rec.onnx
Copy-Item "$CacheDir\ort-LICENSE","$CacheDir\ort-ThirdPartyNotices.txt","$CacheDir\Apache-2.txt" assets
