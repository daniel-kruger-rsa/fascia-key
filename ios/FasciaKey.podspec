Pod::Spec.new do |s|
  s.name           = 'FasciaKey'
  s.version        = '1.0.0'
  s.summary        = 'The Fascia passport key in the Secure Enclave'
  s.description    = 'Makes and uses the passport key in the Secure Enclave, behind Face ID, Touch ID or the passcode.'
  s.author         = 'Fascia'
  s.homepage       = 'https://github.com/daniel-kruger-rsa/fascia-key'
  s.license        = 'Apache-2.0'
  s.platforms      = { :ios => '15.1' }
  s.source         = { git: 'https://github.com/daniel-kruger-rsa/fascia-key.git' }
  s.static_framework = true

  s.dependency 'ExpoModulesCore'

  s.pod_target_xcconfig = {
    'DEFINES_MODULE' => 'YES',
  }

  s.source_files = "**/*.{h,m,mm,swift,hpp,cpp}"
end
