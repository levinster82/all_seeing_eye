FROM 1209k/python2

RUN apt-get update
RUN apt-get -y install ant default-jre-headless wget make gcc libgmp-dev

COPY . /eye

WORKDIR /eye

RUN ant jar

CMD java -jar jar/AllSeeingEye.jar eye.conf
#CMD /eye/addrgen.git/python/gen.py


